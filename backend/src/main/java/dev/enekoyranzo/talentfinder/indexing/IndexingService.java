package dev.enekoyranzo.talentfinder.indexing;

import dev.enekoyranzo.talentfinder.document.Document;
import dev.enekoyranzo.talentfinder.document.DocumentRepository;
import dev.enekoyranzo.talentfinder.storage.CvStorage;
import dev.enekoyranzo.talentfinder.storage.StorageException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Indexa UN documento: lo descarga del almacén, extrae el texto, lo trocea, calcula los vectores
 * y guarda los fragmentos. Sin @Transactional a propósito: no se mantiene una conexión de base de
 * datos abierta mientras se espera al almacén o al modelo. Cada paso de estado es una consulta atómica.
 *
 * Los logs y los códigos de error NUNCA incluyen texto del documento.
 */
@Service
public class IndexingService {

    private static final Logger log = LoggerFactory.getLogger(IndexingService.class);

    public enum Result {
        /** Indexado correctamente. */
        INDEXED,
        /** Fallo definitivo: queda FAILED con un código de motivo. */
        FAILED,
        /** Fallo transitorio: vuelve a PENDING para reintentarlo. */
        RETRY,
        /** No se hizo nada: otro lo tenía, ya estaba indexado, o el documento no existe. */
        SKIPPED
    }

    private final DocumentRepository documents;
    private final CvStorage storage;
    private final PdfTextExtractor extractor;
    private final TextChunker chunker;
    private final TextEmbedder embedder;
    private final ChunkStore chunkStore;
    private final IndexingWorkerProperties props;

    public IndexingService(DocumentRepository documents, CvStorage storage, PdfTextExtractor extractor,
                           TextChunker chunker, TextEmbedder embedder, ChunkStore chunkStore,
                           IndexingWorkerProperties props) {
        this.documents = documents;
        this.storage = storage;
        this.extractor = extractor;
        this.chunker = chunker;
        this.embedder = embedder;
        this.chunkStore = chunkStore;
        this.props = props;
    }

    public Result index(long documentId) {
        // Solo uno de varios hilos (o instancias) simultáneos consigue reservarlo.
        if (documents.claimForIndexing(documentId, Instant.now()) == 0) {
            return Result.SKIPPED;
        }

        Document doc = documents.findById(documentId).orElse(null);
        if (doc == null) {
            return Result.SKIPPED; // borrado entre medias
        }

        try {
            int count = process(doc);
            documents.markIndexed(documentId, Instant.now());
            log.info("Documento {} indexado: {} fragmentos.", documentId, count);
            return Result.INDEXED;

        } catch (ExtractionException e) {
            documents.markFailed(documentId, e.getCode());
            log.warn("Documento {} no indexable: {}", documentId, e.getCode());
            return Result.FAILED;

        } catch (StorageException | EmbeddingException | DataAccessException e) {
            // Si el documento se borró mientras se indexaba, la clave foránea rechazó los fragmentos: no es un fallo.
            if (!documents.existsById(documentId)) {
                return Result.SKIPPED;
            }
            // El intento actual ya está contado (lo incrementó la reserva).
            if (doc.getIndexAttempts() >= props.maxAttempts()) {
                documents.markFailed(documentId, "TRANSIENT_ERROR");
                log.error("Documento {} marcado como fallido tras {} intentos ({}).",
                        documentId, doc.getIndexAttempts(), e.getClass().getSimpleName());
                return Result.FAILED;
            }
            documents.releaseForRetry(documentId);
            log.warn("Documento {}: fallo transitorio ({}), se reintentará (intento {} de {}).",
                    documentId, e.getClass().getSimpleName(), doc.getIndexAttempts(), props.maxAttempts());
            return Result.RETRY;

        } catch (RuntimeException e) {
            documents.markFailed(documentId, "INTERNAL_ERROR");
            log.error("Error inesperado indexando el documento {}", documentId, e);
            return Result.FAILED;
        }
    }

    /** @return número de fragmentos guardados */
    private int process(Document doc) {
        byte[] pdf = storage.get(doc.getStorageKey())
                .orElseThrow(() -> new ExtractionException("OBJECT_MISSING"));

        List<TextChunk> chunks = chunker.chunk(extractor.extract(pdf));
        if (chunks.isEmpty()) {
            throw new ExtractionException("NO_TEXT");
        }

        List<NewChunk> ready = new ArrayList<>(chunks.size());
        int batch = props.embedBatchSize();
        for (int from = 0; from < chunks.size(); from += batch) {
            List<TextChunk> slice = chunks.subList(from, Math.min(from + batch, chunks.size()));
            List<float[]> vectors = embedder.embedPassages(slice.stream().map(TextChunk::content).toList());
            for (int i = 0; i < slice.size(); i++) {
                TextChunk c = slice.get(i);
                ready.add(new NewChunk(c.index(), c.page(), c.content(), vectors.get(i)));
            }
        }

        // Reemplaza los fragmentos anteriores en una sola transacción: durante un reindexado el
        // documento sigue siendo encontrable con los fragmentos viejos hasta este momento.
        chunkStore.replace(doc.getOrganizationId(), doc.getId(), embedder.modelId(), ready);
        return ready.size();
    }
}