package dev.enekoyranzo.talentfinder.search;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** limit es opcional: por defecto 10, máximo 20. */
public record SearchRequest(
        @NotBlank @Size(max = 500) String query,
        @Min(1) @Max(20) Integer limit
) {
}