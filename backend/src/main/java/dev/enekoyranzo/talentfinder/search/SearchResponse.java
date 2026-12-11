package dev.enekoyranzo.talentfinder.search;

import java.util.List;

/**
 * results: documentos que superan los umbrales, del más al menos parecido.
 * discarded: cuántos resultados se descartaron por no ser suficientemente parecidos.
 * Si results está vacío y discarded > 0, no es que no haya CVs: es que ninguno se parece lo bastante.
 */
public record SearchResponse(List<SearchHit> results, int discarded) {
}