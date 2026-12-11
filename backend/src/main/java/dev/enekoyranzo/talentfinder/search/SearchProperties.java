package dev.enekoyranzo.talentfinder.search;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "app.search")
public record SearchProperties(
        /*
         * Similitud coseno mínima para devolver un resultado. 0 = sin umbral.
         * Los modelos E5 dan 0,70-0,85 incluso para textos sin relación: el valor debe calibrarse
         * con consultas reales, no fijarse a ojo.
         */
        @DecimalMin("0.0") @DecimalMax("1.0") double minScore,
        /* Un resultado se descarta si su puntuación queda a más de este margen del mejor. 1 = sin límite. */
        @DecimalMin("0.0") @DecimalMax("1.0") double maxGap
) {
}