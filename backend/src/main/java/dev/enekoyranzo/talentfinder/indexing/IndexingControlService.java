package dev.enekoyranzo.talentfinder.indexing;

import dev.enekoyranzo.talentfinder.document.DocumentRepository;
import dev.enekoyranzo.talentfinder.document.IndexStatus;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class IndexingControlService {

    public record Status(long pending, long indexing, long indexed, long failed) {
    }

    private final DocumentRepository documents;

    public IndexingControlService(DocumentRepository documents) {
        this.documents = documents;
    }

    @Transactional(readOnly = true)
    public Status status(Long organizationId) {
        long pending = 0;
        long indexing = 0;
        long indexed = 0;
        long failed = 0;
        for (DocumentRepository.StatusCount c : documents.countByIndexStatus(organizationId)) {
            switch (c.getStatus()) {
                case PENDING -> pending = c.getTotal();
                case INDEXING -> indexing = c.getTotal();
                case INDEXED -> indexed = c.getTotal();
                case FAILED -> failed = c.getTotal();
            }
        }
        return new Status(pending, indexing, indexed, failed);
    }

    public void reindexDocument(Long organizationId, Long documentId) {
        // 404 también cuando el documento existe en otra organización: no se revela su existencia.
        documents.findByIdAndOrganizationId(documentId, organizationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Documento no encontrado."));

        if (documents.requeueFinished(documentId, organizationId) == 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Solo se puede reindexar un documento ya indexado o fallido.");
        }
    }

    /** @return cuántos documentos se han puesto en cola */
    public int reindexAll(Long organizationId) {
        return documents.requeueAllFinished(organizationId);
    }
}