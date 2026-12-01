package dev.enekoyranzo.talentfinder.indexing;

import dev.enekoyranzo.talentfinder.document.DocumentRepository;
import dev.enekoyranzo.talentfinder.support.AbstractIntegrationTest;
import dev.enekoyranzo.talentfinder.support.TestApp;
import dev.enekoyranzo.talentfinder.support.TestPdfs;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

class IndexingServiceIntegrationTest extends AbstractIntegrationTest {

    private static final String SENTENCE = "Ingeniero de software con experiencia en desarrollo backend con Java, "
            + "Spring Boot y PostgreSQL, diseño de APIs REST seguras y despliegue de servicios en contenedores. ";

    @Autowired
    IndexingService indexing;

    @Autowired
    DocumentRepository documents;

    @Autowired
    TextEmbedder embedder;

    private long uploadWithText(TestApp.Tenant t) {
        var r = t.admin().upload("/documents", "cv-" + TestApp.unique() + ".pdf",
                TestPdfs.withText(SENTENCE.repeat(6), SENTENCE.repeat(6)), null);
        assertThat(r.status()).isEqualTo(201);
        return r.id();
    }

    private String status(long doc) {
        return jdbc.queryForObject("select index_status from documents where id = ?", String.class, doc);
    }

    private String error(long doc) {
        return jdbc.queryForObject("select index_error from documents where id = ?", String.class, doc);
    }

    private int chunkCount(long doc) {
        return jdbc.queryForObject("select count(*) from document_chunks where document_id = ?", Integer.class, doc);
    }

    // ------------------------------------------------------------------- éxito
    @Test
    void indexaUnPdfConTextoYGuardaFragmentosCoherentes() {
        TestApp.Tenant t = app().newTenant();
        long doc = uploadWithText(t);

        assertThat(indexing.index(doc)).isEqualTo(IndexingService.Result.INDEXED);

        assertThat(status(doc)).isEqualTo("INDEXED");
        assertThat(error(doc)).isNull();
        assertThat(jdbc.queryForObject("select indexed_at is not null from documents where id = ?",
                Boolean.class, doc)).isTrue();

        // PostgreSQL no admite el carácter nulo en texto, así que no hace falta comprobarlo aquí.
        List<Map<String, Object>> rows = jdbc.queryForList("""
                select chunk_index, page_number, length(content) as len, organization_id, embedding_model,
                       vector_dims(embedding) as dims
                from document_chunks where document_id = ? order by chunk_index
                """, doc);
        assertThat(rows.size()).isGreaterThanOrEqualTo(2);
        for (int i = 0; i < rows.size(); i++) {
            Map<String, Object> row = rows.get(i);
            assertThat(((Number) row.get("chunk_index")).intValue()).isEqualTo(i);
            assertThat(((Number) row.get("page_number")).intValue()).isBetween(1, 2);
            assertThat(((Number) row.get("len")).intValue()).isBetween(1, 1100);
            assertThat(((Number) row.get("organization_id")).longValue()).isEqualTo(t.organizationId());
            assertThat(row.get("embedding_model")).isEqualTo(embedder.modelId());
            assertThat(((Number) row.get("dims")).intValue()).isEqualTo(384);
        }
    }

    @Test
    void elIndexadoNoModificaElDocumentoNiSuArchivo() {
        TestApp.Tenant t = app().newTenant();
        long doc = uploadWithText(t);
        int objectsBefore = storage.size();

        indexing.index(doc);

        assertThat(storage.size()).isEqualTo(objectsBefore);
        assertThat(t.admin().get("/documents/" + doc + "/file").status()).isEqualTo(200);
    }

    // ----------------------------------------------------------- fallos definitivos
    @Test
    void unPdfSinTextoQuedaFallidoConNoTextYSinFragmentos() {
        TestApp.Tenant t = app().newTenant();
        long doc = app().uploadPdf(t.admin(), null); // PDF con una página en blanco

        assertThat(indexing.index(doc)).isEqualTo(IndexingService.Result.FAILED);

        assertThat(status(doc)).isEqualTo("FAILED");
        assertThat(error(doc)).isEqualTo("NO_TEXT");
        assertThat(chunkCount(doc)).isZero();
    }

    @Test
    void siElObjetoNoEstaEnElAlmacenQuedaFallidoConObjectMissing() {
        TestApp.Tenant t = app().newTenant();
        long doc = uploadWithText(t);
        storage.reset();

        assertThat(indexing.index(doc)).isEqualTo(IndexingService.Result.FAILED);

        assertThat(error(doc)).isEqualTo("OBJECT_MISSING");
    }

    // ---------------------------------------------------------- fallos transitorios
    @Test
    void unFalloDelAlmacenSeReintentaYTrasLosIntentosMaximosFalla() {
        TestApp.Tenant t = app().newTenant();
        long doc = uploadWithText(t);
        storage.setFailing(true);

        assertThat(indexing.index(doc)).isEqualTo(IndexingService.Result.RETRY);
        assertThat(status(doc)).isEqualTo("PENDING");

        assertThat(indexing.index(doc)).isEqualTo(IndexingService.Result.RETRY);
        assertThat(indexing.index(doc)).isEqualTo(IndexingService.Result.FAILED);

        assertThat(status(doc)).isEqualTo("FAILED");
        assertThat(error(doc)).isEqualTo("TRANSIENT_ERROR");
        assertThat(jdbc.queryForObject("select index_attempts from documents where id = ?",
                Integer.class, doc)).isEqualTo(3);
    }

    @Test
    void sielAlmacenVuelveAntesDelLimiteElDocumentoSeIndexa() {
        TestApp.Tenant t = app().newTenant();
        long doc = uploadWithText(t);
        storage.setFailing(true);
        assertThat(indexing.index(doc)).isEqualTo(IndexingService.Result.RETRY);

        storage.setFailing(false);

        assertThat(indexing.index(doc)).isEqualTo(IndexingService.Result.INDEXED);
        assertThat(status(doc)).isEqualTo("INDEXED");
    }

    // --------------------------------------------------------------- idempotencia
    @Test
    void unDocumentoYaIndexadoNoSeVuelveAIndexar() {
        TestApp.Tenant t = app().newTenant();
        long doc = uploadWithText(t);
        indexing.index(doc);
        int chunks = chunkCount(doc);

        assertThat(indexing.index(doc)).isEqualTo(IndexingService.Result.SKIPPED);

        assertThat(chunkCount(doc)).isEqualTo(chunks);
    }

    @Test
    void unDocumentoInexistenteSeIgnora() {
        assertThat(indexing.index(999_999_999L)).isEqualTo(IndexingService.Result.SKIPPED);
    }

    @Test
    void conVariosHilosSimultaneosSoloUnoIndexaElDocumento() throws Exception {
        TestApp.Tenant t = app().newTenant();
        long doc = uploadWithText(t);
        int threads = 4;
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch go = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        List<IndexingService.Result> results = new ArrayList<>();
        try {
            List<Future<IndexingService.Result>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    go.await();
                    return indexing.index(doc);
                }));
            }
            ready.await();
            go.countDown();
            for (Future<IndexingService.Result> f : futures) {
                results.add(f.get(60, TimeUnit.SECONDS));
            }
        } finally {
            pool.shutdownNow();
        }

        assertThat(results).filteredOn(r -> r == IndexingService.Result.INDEXED).hasSize(1);
        assertThat(results).filteredOn(r -> r == IndexingService.Result.SKIPPED).hasSize(threads - 1);
        assertThat(status(doc)).isEqualTo("INDEXED");
    }

    // ------------------------------------------------------------------ reindexado
    @Test
    void reindexarSustituyeLosFragmentosSinDuplicar() {
        TestApp.Tenant t = app().newTenant();
        long doc = uploadWithText(t);
        indexing.index(doc);
        int first = chunkCount(doc);

        assertThat(documents.requeueFinished(doc, t.organizationId())).isEqualTo(1);
        assertThat(indexing.index(doc)).isEqualTo(IndexingService.Result.INDEXED);

        assertThat(chunkCount(doc)).isEqualTo(first);
    }

    @Test
    void unReindexadoFallidoNoDejaElDocumentoSinFragmentosAntiguos() {
        TestApp.Tenant t = app().newTenant();
        long doc = uploadWithText(t);
        indexing.index(doc);
        int before = chunkCount(doc);
        documents.requeueFinished(doc, t.organizationId());

        storage.setFailing(true);
        assertThat(indexing.index(doc)).isEqualTo(IndexingService.Result.RETRY);

        // Sigue siendo encontrable con los fragmentos de antes.
        assertThat(chunkCount(doc)).isEqualTo(before);
    }

    // ----------------------------------------------------------------- aislamiento
    @Test
    void losFragmentosDeCadaDocumentoSoloPertenecenASuOrganizacion() {
        TestApp.Tenant a = app().newTenant();
        TestApp.Tenant b = app().newTenant();
        long docA = uploadWithText(a);
        long docB = uploadWithText(b);

        indexing.index(docA);
        indexing.index(docB);

        assertThat(jdbc.queryForObject(
                "select count(*) from document_chunks where document_id = ? and organization_id <> ?",
                Integer.class, docA, a.organizationId())).isZero();
        assertThat(jdbc.queryForObject(
                "select count(*) from document_chunks where document_id = ? and organization_id <> ?",
                Integer.class, docB, b.organizationId())).isZero();
    }

    // ------------------------------------------------------------------- borrado
    @Test
    void borrarUnDocumentoIndexadoBorraSuTextoYSusVectores() {
        TestApp.Tenant t = app().newTenant();
        long doc = uploadWithText(t);
        indexing.index(doc);
        assertThat(chunkCount(doc)).isPositive();

        assertThat(t.admin().delete("/documents/" + doc).status()).isEqualTo(204);

        assertThat(chunkCount(doc)).isZero();
    }
}