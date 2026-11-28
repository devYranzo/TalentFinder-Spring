package dev.enekoyranzo.talentfinder.indexing;

import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "app.indexing")
public record IndexingProperties(
        /** Tamaño objetivo de cada fragmento, en caracteres. */
        @Min(200) int chunkSize,
        /** Texto que se repite entre fragmentos consecutivos, para no perder el contexto en los cortes. */
        @Min(0) int chunkOverlap,
        /** Una cola de texto menor que esto se añade al fragmento anterior. */
        @Min(50) int minChunkSize,
        /** Más texto que esto en un documento se considera anómalo y falla (no se trunca). */
        @Min(1000) int maxCharsPerDocument,
        @Min(1) int maxPages
) {

    public IndexingProperties {
        if (chunkOverlap >= chunkSize / 2) {
            throw new IllegalArgumentException("chunk-overlap debe ser menor que la mitad de chunk-size.");
        }
        if (minChunkSize > chunkSize / 2) {
            throw new IllegalArgumentException("min-chunk-size no puede superar la mitad de chunk-size.");
        }
    }
}