package dev.enekoyranzo.talentfinder.search;

/**
 * Un documento encontrado. score = similitud coseno del mejor fragmento (más alto = más parecido).
 * Es una medida de parecido con la consulta, NO de idoneidad del candidato.
 * No expone storageKey ni sha256: son detalles internos.
 */
public record SearchHit(
        Long documentId,
        String filename,
        Long folderId,
        int page,
        double score,
        String snippet
) {
}