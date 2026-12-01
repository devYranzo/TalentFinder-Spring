package dev.enekoyranzo.talentfinder.search;

import dev.enekoyranzo.talentfinder.indexing.TextEmbedder;
import dev.enekoyranzo.talentfinder.indexing.TextNormalizer;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

/**
 * Sin @Transactional a propósito: calcular el vector de la consulta lleva tiempo y no se debe
 * mantener una conexión de base de datos abierta mientras tanto.
 */
@Service
public class SearchService {

    static final int DEFAULT_LIMIT = 10;
    static final int MAX_LIMIT = 20;
    static final int MAX_QUERY_CHARS = 500;
    static final int SNIPPET_CHARS = 300;

    private final TextEmbedder embedder;
    private final SearchStore store;

    public SearchService(TextEmbedder embedder, SearchStore store) {
        this.embedder = embedder;
        this.store = store;
    }

    public List<SearchHit> search(Long organizationId, Long userId, String rawQuery, Integer limit) {
        // Misma normalización que los documentos: así consulta y fragmentos se comparan en igualdad de condiciones.
        String query = TextNormalizer.normalize(rawQuery);
        if (query.isEmpty() || query.length() > MAX_QUERY_CHARS) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La consulta no es válida.");
        }
        int n = limit == null ? DEFAULT_LIMIT : limit;
        if (n < 1 || n > MAX_LIMIT) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El límite no es válido.");
        }

        float[] vector = embedder.embedQuery(query);
        List<SearchHit> hits = store.findBest(organizationId, embedder.modelId(), vector, n).stream()
                .map(r -> new SearchHit(r.documentId(), r.filename(), r.folderId(), r.page(),
                        round(r.score()), snippet(r.content())))
                .toList();

        store.recordQuery(organizationId, userId, query, hits.size(), embedder.modelId());
        return hits;
    }

    // --------------------------------------------------------------- helpers
    private static double round(double score) {
        return Math.round(score * 10_000d) / 10_000d;
    }

    /** Recorta en un límite de palabra, sin partir un par sustituto (emoji). */
    static String snippet(String content) {
        String text = content.strip();
        if (text.length() <= SNIPPET_CHARS) {
            return text;
        }
        int cut = SNIPPET_CHARS;
        while (cut > SNIPPET_CHARS / 2 && !Character.isWhitespace(text.charAt(cut))) {
            cut--;
        }
        if (cut == SNIPPET_CHARS / 2) {
            cut = SNIPPET_CHARS;
            if (Character.isLowSurrogate(text.charAt(cut))) {
                cut--;
            }
        }
        return text.substring(0, cut).strip() + "…";
    }
}