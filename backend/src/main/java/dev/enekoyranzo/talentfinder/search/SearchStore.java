package dev.enekoyranzo.talentfinder.search;

import dev.enekoyranzo.talentfinder.indexing.ChunkStore;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Consultas de búsqueda y registro de consultas. Usa JDBC porque el tipo "vector" no está mapeado en JPA.
 * Toda consulta lleva organizationId: la búsqueda nunca cruza organizaciones.
 */
@Repository
public class SearchStore {

    private final JdbcTemplate jdbc;

    public SearchStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Fila sin recortar: el texto completo del fragmento lo recorta el servicio. */
    public record Row(Long documentId, String filename, Long folderId, int page, double score, String content) {
    }

    /**
     * Búsqueda exacta por distancia coseno (los vectores están normalizados).
     * Un resultado por documento: el fragmento más cercano. Solo fragmentos del modelo indicado.
     */
    public List<Row> findBest(long organizationId, String modelId, float[] queryVector, int limit) {
        String literal = ChunkStore.toVectorLiteral(queryVector);
        return jdbc.query("""
                        select b.document_id, d.original_filename, d.folder_id, b.page_number, b.content, b.score
                        from (
                            select distinct on (c.document_id)
                                   c.document_id, c.page_number, c.content,
                                   1 - (c.embedding <=> cast(? as vector)) as score
                            from document_chunks c
                            where c.organization_id = ? and c.embedding_model = ?
                            order by c.document_id, c.embedding <=> cast(? as vector)
                        ) b
                        join documents d on d.id = b.document_id and d.organization_id = ?
                        order by b.score desc, b.document_id
                        limit ?
                        """,
                (rs, i) -> new Row(
                        rs.getLong("document_id"),
                        rs.getString("original_filename"),
                        rs.getObject("folder_id", Long.class),
                        rs.getInt("page_number"),
                        rs.getDouble("score"),
                        rs.getString("content")),
                literal, organizationId, modelId, literal, organizationId, limit);
    }

    public void recordQuery(long organizationId, long userId, String query, int resultCount, String modelId) {
        jdbc.update("""
                        insert into search_log (organization_id, user_id, query, result_count, embedding_model)
                        values (?, ?, ?, ?, ?)
                        """,
                organizationId, userId, query, resultCount, modelId);
    }
}