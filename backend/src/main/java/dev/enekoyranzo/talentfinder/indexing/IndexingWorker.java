package dev.enekoyranzo.talentfinder.indexing;

import dev.enekoyranzo.talentfinder.document.DocumentRepository;
import dev.enekoyranzo.talentfinder.document.IndexStatus;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Cada pocos segundos recoge documentos PENDING y los indexa en un grupo de hilos acotado.
 * Se desactiva con app.indexing.worker.enabled=false (tests).
 *
 * Limitación conocida: PDFBox no se puede interrumpir a mitad de un documento. Un PDF hostil que
 * cuelgue el análisis ocuparía un hilo hasta reiniciar. Los límites de tamaño, páginas y texto lo
 * acotan, pero no lo eliminan.
 */
@Component
@ConditionalOnProperty(name = "app.indexing.worker.enabled", havingValue = "true", matchIfMissing = true)
public class IndexingWorker {

    private static final Logger log = LoggerFactory.getLogger(IndexingWorker.class);

    private final DocumentRepository documents;
    private final IndexingService service;
    private final IndexingWorkerProperties props;
    private final ExecutorService pool;
    private final AtomicInteger inFlight = new AtomicInteger();

    public IndexingWorker(DocumentRepository documents, IndexingService service, IndexingWorkerProperties props) {
        this.documents = documents;
        this.service = service;
        this.props = props;
        this.pool = Executors.newFixedThreadPool(props.threads(),
                Thread.ofPlatform().name("indexing-", 1).factory());
    }

    @Scheduled(fixedDelayString = "${app.indexing.worker.poll-interval-ms:5000}")
    public void poll() {
        // Nunca hay más tareas en vuelo que hilos: la cola no crece.
        int free = props.threads() - inFlight.get();
        if (free <= 0) {
            return;
        }

        List<Long> ids = documents.findIdsByIndexStatus(IndexStatus.PENDING, PageRequest.of(0, free));
        for (Long id : ids) {
            inFlight.incrementAndGet();
            try {
                pool.execute(() -> run(id));
            } catch (RejectedExecutionException e) {
                inFlight.decrementAndGet();
            }
        }
    }

    /** Los documentos que quedaron en INDEXING (la aplicación se cerró a medias) vuelven a PENDING. */
    @Scheduled(fixedDelay = 60_000, initialDelay = 30_000)
    public void recoverStuck() {
        Instant cutoff = Instant.now().minus(Duration.ofMinutes(props.stuckTimeoutMinutes()));
        int n = documents.requeueStuck(cutoff);
        if (n > 0) {
            log.warn("{} documento(s) atascados en INDEXING vuelven a PENDING.", n);
        }
    }

    private void run(long id) {
        try {
            service.index(id);
        } catch (RuntimeException e) {
            log.error("Error no controlado en el trabajador al indexar el documento {}", id, e);
        } finally {
            inFlight.decrementAndGet();
        }
    }

    @PreDestroy
    void shutdown() {
        // Lo que no termine queda en INDEXING y lo recupera recoverStuck() al volver a arrancar.
        pool.shutdown();
        try {
            if (!pool.awaitTermination(30, TimeUnit.SECONDS)) {
                pool.shutdownNow();
            }
        } catch (InterruptedException e) {
            pool.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
}