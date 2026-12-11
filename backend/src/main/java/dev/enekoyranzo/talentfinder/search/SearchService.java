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
    private final SearchProperties props;

    public SearchService(TextEmbedder embedder, SearchStore store, SearchProperties props) {
        this.embedder = embedder;
        this.store = store;
        this.props = props;
    }

    public SearchResponse search(Long organizationId, Long userId, String rawQuery, Integer limit) {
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
        List<SearchStore.Row> rows = store.findBest(organizationId, embedder.modelId(), vector, n);

        List<SearchStore.Row> kept = applyThresholds(rows, props.minScore(), props.maxGap());
        int discarded = rows.size() - kept.size();

        List<SearchHit> hits = kept.stream()
                .map(r -> new SearchHit(r.documentId(), r.filename(), r.folderId(), r.page(),
                        round(r.score()), snippet(r.content())))
                .toList();

        // Se registra cuántos resultados se devolvieron de verdad, no cuántos se encontraron.
        store.recordQuery(organizationId, userId, query, hits.size(), embedder.modelId());
        return new SearchResponse(hits, discarded);
    }

    /**
     * Conserva las filas con score >= minScore y a no más de maxGap del mejor.
     * Las filas llegan ordenadas de mayor a menor puntuación. Compara con la puntuación sin redondear.
     */
    static List<SearchStore.Row> applyThresholds(List<SearchStore.Row> rows, double minScore, double maxGap) {
        if (rows.isEmpty()) {
            return rows;
        }
        double best = rows.get(0).score();
        double floor = Math.max(minScore, best - maxGap);
        return rows.stream().filter(r -> r.score() >= floor).toList();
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