package dev.enekoyranzo.talentfinder.indexing;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "app.indexing.worker")
public record IndexingWorkerProperties(
        boolean enabled,
        /* Documentos indexándose a la vez. Con 1 se evita cualquier duda sobre concurrencia en el modelo. */
        @Min(1) @Max(8) int threads,
        @Min(500) long pollIntervalMs,
        /* Un documento en INDEXING más tiempo que esto se considera atascado y vuelve a PENDING. */
        @Min(1) int stuckTimeoutMinutes,
        /* Intentos antes de dar por fallido un documento por errores transitorios. */
        @Min(1) int maxAttempts,
        @Min(1) @Max(64) int embedBatchSize
) {
}