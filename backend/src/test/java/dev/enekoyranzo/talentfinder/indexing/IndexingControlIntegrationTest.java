package dev.enekoyranzo.talentfinder.indexing;

import dev.enekoyranzo.talentfinder.document.DocumentRepository;
import dev.enekoyranzo.talentfinder.support.AbstractIntegrationTest;
import dev.enekoyranzo.talentfinder.support.ApiClient;
import dev.enekoyranzo.talentfinder.support.ApiClient.Csrf;
import dev.enekoyranzo.talentfinder.support.ApiClient.Response;
import dev.enekoyranzo.talentfinder.support.TestApp;
import dev.enekoyranzo.talentfinder.user.Role;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class IndexingControlIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    DocumentRepository documents;

    @Autowired
    TextEmbedder embedder;

    private long indexed(TestApp.Tenant t) {
        long doc = app().uploadPdf(t.admin(), null);
        documents.claimForIndexing(doc, Instant.now());
        documents.markIndexed(doc, Instant.now());
        return doc;
    }

    private long failed(TestApp.Tenant t) {
        long doc = app().uploadPdf(t.admin(), null);
        documents.claimForIndexing(doc, Instant.now());
        documents.markFailed(doc, "NO_TEXT");
        return doc;
    }

    private String status(long doc) {
        return jdbc.queryForObject("select index_status from documents where id = ?", String.class, doc);
    }

    // ------------------------------------------------------------------ estado
    @Test
    void elEstadoCuentaLosDocumentosPorEstadoYMuestraElModelo() {
        TestApp.Tenant t = app().newTenant();
        indexed(t);
        failed(t);
        app().uploadPdf(t.admin(), null); // sigue PENDING

        Response r = t.admin().get("/indexing/status");

        assertThat(r.status()).isEqualTo(200);
        assertThat(r.field("pending")).isEqualTo("1");
        assertThat(r.field("indexing")).isEqualTo("0");
        assertThat(r.field("indexed")).isEqualTo("1");
        assertThat(r.field("failed")).isEqualTo("1");
        assertThat(r.field("embeddingModel")).isEqualTo(embedder.modelId());
    }

    @Test
    void elEstadoSoloCuentaLosDocumentosDeLaPropiaOrganizacion() {
        TestApp.Tenant a = app().newTenant();
        TestApp.Tenant b = app().newTenant();
        indexed(a);
        indexed(a);
        failed(b);

        assertThat(a.admin().get("/indexing/status").field("indexed")).isEqualTo("2");
        assertThat(a.admin().get("/indexing/status").field("failed")).isEqualTo("0");
        assertThat(b.admin().get("/indexing/status").field("failed")).isEqualTo("1");
        assertThat(b.admin().get("/indexing/status").field("indexed")).isEqualTo("0");
    }

    @Test
    void sinSesionElEstadoDa401YUnRecruiterPuedeVerlo() {
        TestApp.Tenant t = app().newTenant();
        ApiClient recruiter = app().addMember(t, Role.RECRUITER).client();

        assertThat(new ApiClient(baseUrl()).get("/indexing/status").status()).isEqualTo(401);
        assertThat(recruiter.get("/indexing/status").status()).isEqualTo(200);
    }

    // ------------------------------------------------------- reindexar un documento
    @Test
    void reindexarUnDocumentoFallidoLoDevuelveAPendienteYQuedaAuditado() {
        TestApp.Tenant t = app().newTenant();
        long doc = failed(t);

        Response r = t.admin().post("/indexing/documents/" + doc);

        assertThat(r.status()).isEqualTo(202);
        assertThat(r.field("indexStatus")).isEqualTo("PENDING");
        assertThat(status(doc)).isEqualTo("PENDING");
        String details = jdbc.queryForObject("""
                select details from audit_log
                where organization_id = ? and action = 'INDEX_REINDEX' order by id desc limit 1
                """, String.class, t.organizationId());
        assertThat(details).isEqualTo("document=" + doc);
    }

    @Test
    void reindexarUnDocumentoYaIndexadoTambienFunciona() {
        TestApp.Tenant t = app().newTenant();
        long doc = indexed(t);

        assertThat(t.admin().post("/indexing/documents/" + doc).status()).isEqualTo(202);
        assertThat(status(doc)).isEqualTo("PENDING");
    }

    @Test
    void unDocumentoPendienteOEnCursoNoSePuedeReindexar() {
        TestApp.Tenant t = app().newTenant();
        long pending = app().uploadPdf(t.admin(), null);
        long running = app().uploadPdf(t.admin(), null);
        documents.claimForIndexing(running, Instant.now());

        assertThat(t.admin().post("/indexing/documents/" + pending).status()).isEqualTo(409);
        assertThat(t.admin().post("/indexing/documents/" + running).status()).isEqualTo(409);
        assertThat(status(running)).isEqualTo("INDEXING"); // no se ha tocado
    }

    @Test
    void reindexarUnDocumentoAjenoOInexistenteDa404() {
        TestApp.Tenant a = app().newTenant();
        TestApp.Tenant b = app().newTenant();
        long docOfA = failed(a);

        assertThat(b.admin().post("/indexing/documents/" + docOfA).status()).isEqualTo(404);
        assertThat(b.admin().post("/indexing/documents/999999999").status()).isEqualTo(404);
        assertThat(status(docOfA)).isEqualTo("FAILED");
    }

    @Test
    void reindexarExigeCsrfYSesion() {
        TestApp.Tenant t = app().newTenant();
        long doc = failed(t);

        assertThat(t.admin().post("/indexing/documents/" + doc, Csrf.NONE).status()).isEqualTo(403);
        assertThat(new ApiClient(baseUrl()).post("/indexing/documents/" + doc).status()).isEqualTo(401);
    }

    // -------------------------------------------------- reindexar toda la organización
    @Test
    void reindexarTodoPoneEnColaSoloLosDocumentosTerminados() {
        TestApp.Tenant t = app().newTenant();
        long i1 = indexed(t);
        long f1 = failed(t);
        long pending = app().uploadPdf(t.admin(), null);
        long running = app().uploadPdf(t.admin(), null);
        documents.claimForIndexing(running, Instant.now());

        Response r = t.admin().post("/indexing/reindex-all");

        assertThat(r.status()).isEqualTo(200);
        assertThat(r.field("queued")).isEqualTo("2");
        assertThat(List.of(status(i1), status(f1), status(pending))).containsOnly("PENDING");
        assertThat(status(running)).isEqualTo("INDEXING");
    }

    @Test
    void reindexarTodoSoloAfectaALaPropiaOrganizacion() {
        TestApp.Tenant a = app().newTenant();
        TestApp.Tenant b = app().newTenant();
        indexed(a);
        long docOfB = indexed(b);

        a.admin().post("/indexing/reindex-all");

        assertThat(status(docOfB)).isEqualTo("INDEXED");
    }

    @Test
    void reindexarTodoSoloLoPuedeUnAdministradorYQuedaAuditadoSinDatosPersonales() {
        TestApp.Tenant t = app().newTenant();
        ApiClient recruiter = app().addMember(t, Role.RECRUITER).client();
        indexed(t);
        indexed(t);

        assertThat(recruiter.post("/indexing/reindex-all").status()).isEqualTo(403);
        assertThat(t.admin().post("/indexing/reindex-all").status()).isEqualTo(200);

        String details = jdbc.queryForObject("""
                select details from audit_log
                where organization_id = ? and action = 'INDEX_REINDEX_ALL' order by id desc limit 1
                """, String.class, t.organizationId());
        assertThat(details).isEqualTo("queued=2");
    }
}