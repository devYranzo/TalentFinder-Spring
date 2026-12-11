package dev.enekoyranzo.talentfinder.search;

import dev.enekoyranzo.talentfinder.indexing.IndexingService;
import dev.enekoyranzo.talentfinder.support.AbstractIntegrationTest;
import dev.enekoyranzo.talentfinder.support.ApiClient;
import dev.enekoyranzo.talentfinder.support.ApiClient.Csrf;
import dev.enekoyranzo.talentfinder.support.ApiClient.Response;
import dev.enekoyranzo.talentfinder.support.TestApp;
import dev.enekoyranzo.talentfinder.support.TestPdfs;
import dev.enekoyranzo.talentfinder.user.Role;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static dev.enekoyranzo.talentfinder.support.ApiClient.obj;
import static org.assertj.core.api.Assertions.assertThat;

class SearchIntegrationTest extends AbstractIntegrationTest {

    private static final String JAVA_CV =
            "Desarrollador backend con experiencia en Java, Spring y PostgreSQL. Diseño de APIs REST y microservicios. ";
    private static final String COOK_CV =
            "Cocinero de restaurante especializado en cocina mediterranea, pescados y arroces. Gestion de cocina y compras. ";

    @Autowired
    IndexingService indexing;

    /** Sube un CV con texto, lo indexa y devuelve su id. El texto se repite para que tenga varios fragmentos. */
    private long indexed(TestApp.Tenant t, String text) {
        long doc = t.admin().upload("/documents", "cv-" + TestApp.unique() + ".pdf",
                TestPdfs.withText(text.repeat(20)), null).id();
        assertThat(indexing.index(doc)).isEqualTo(IndexingService.Result.INDEXED);
        return doc;
    }

    private Response search(ApiClient c, String query) {
        return c.postJson("/search", obj("query", query));
    }

    private static List<Long> documentIds(Response r) {
        Matcher m = Pattern.compile("\"documentId\"\\s*:\\s*(\\d+)").matcher(r.body());
        List<Long> ids = new ArrayList<>();
        while (m.find()) {
            ids.add(Long.parseLong(m.group(1)));
        }
        return ids;
    }

    private static List<Double> scores(Response r) {
        Matcher m = Pattern.compile("\"score\"\\s*:\\s*(-?[0-9.]+)").matcher(r.body());
        List<Double> scores = new ArrayList<>();
        while (m.find()) {
            scores.add(Double.parseDouble(m.group(1)));
        }
        return scores;
    }

    // --------------------------------------------------------------- resultados
    @Test
    void elDocumentoMasParecidoSaleElPrimeroConSuEvidencia() {
        TestApp.Tenant t = app().newTenant();
        long cook = indexed(t, COOK_CV);
        long java = indexed(t, JAVA_CV);

        Response r = search(t.admin(), "programador Java Spring");

        assertThat(r.status()).isEqualTo(200);
        assertThat(documentIds(r)).containsExactly(java, cook);
        assertThat(scores(r).get(0)).isGreaterThan(scores(r).get(1));
        assertThat(r.field("filename")).startsWith("cv-");
        assertThat(r.field("page")).isEqualTo("1");
        assertThat(r.field("snippet")).contains("Java");
        assertThat(r.field("discarded")).isEqualTo("0");
    }

    @Test
    void cadaDocumentoApareceUnaSolaVezAunqueTengaVariosFragmentos() {
        TestApp.Tenant t = app().newTenant();
        long java = indexed(t, JAVA_CV);
        assertThat(jdbc.queryForObject("select count(*) from document_chunks where document_id = ?",
                Integer.class, java)).isGreaterThan(1);

        Response r = search(t.admin(), "Java Spring PostgreSQL");

        assertThat(documentIds(r)).containsExactly(java);
    }

    @Test
    void elFragmentoDevueltoSeRecortaYElLimiteSeRespeta() {
        TestApp.Tenant t = app().newTenant();
        indexed(t, JAVA_CV);
        indexed(t, JAVA_CV + "Uno. ");
        indexed(t, JAVA_CV + "Dos. ");

        Response limited = t.admin().postJson("/search", obj("query", "Java Spring", "limit", 2));

        assertThat(limited.status()).isEqualTo(200);
        assertThat(documentIds(limited)).hasSize(2);
        assertThat(limited.field("snippet").length()).isLessThanOrEqualTo(SearchService.SNIPPET_CHARS + 1);
        assertThat(documentIds(search(t.admin(), "Java Spring"))).hasSize(3);
    }

    @Test
    void sinDocumentosIndexadosLaRespuestaEsUnaListaVacia() {
        TestApp.Tenant t = app().newTenant();
        app().uploadPdf(t.admin(), null); // sigue PENDING: no tiene fragmentos

        Response r = search(t.admin(), "Java");

        assertThat(r.status()).isEqualTo(200);
        assertThat(documentIds(r)).isEmpty();
        assertThat(r.field("discarded")).isEqualTo("0");
    }

    @Test
    void laRespuestaNoExponeDetallesInternos() {
        TestApp.Tenant t = app().newTenant();
        indexed(t, JAVA_CV);

        Response r = search(t.admin(), "Java");

        assertThat(r.body()).doesNotContain("storageKey").doesNotContain("sha256").doesNotContain("org_");
    }

    @Test
    void unDocumentoBorradoDejaDeAparecer() {
        TestApp.Tenant t = app().newTenant();
        long doc = indexed(t, JAVA_CV);
        assertThat(documentIds(search(t.admin(), "Java"))).containsExactly(doc);

        assertThat(t.admin().delete("/documents/" + doc).status()).isEqualTo(204);

        assertThat(documentIds(search(t.admin(), "Java"))).isEmpty();
    }

    // ------------------------------------------------------------- aislamiento
    @Test
    void unaOrganizacionNuncaVeLosDocumentosDeOtra() {
        TestApp.Tenant a = app().newTenant();
        TestApp.Tenant b = app().newTenant();
        long docOfA = indexed(a, JAVA_CV);
        long docOfB = indexed(b, COOK_CV);

        Response fromB = search(b.admin(), "programador Java Spring");
        Response fromA = search(a.admin(), "cocinero restaurante");

        assertThat(documentIds(fromB)).containsExactly(docOfB).doesNotContain(docOfA);
        assertThat(documentIds(fromA)).containsExactly(docOfA).doesNotContain(docOfB);
    }

    // ------------------------------------------------------------------ permisos
    @Test
    void sinSesionDa401YSinCsrfDa403() {
        TestApp.Tenant t = app().newTenant();

        assertThat(search(new ApiClient(baseUrl()), "Java").status()).isEqualTo(401);
        assertThat(t.admin().postJson("/search", obj("query", "Java"), Csrf.NONE).status()).isEqualTo(403);
    }

    @Test
    void unRecruiterPuedeBuscar() {
        TestApp.Tenant t = app().newTenant();
        ApiClient recruiter = app().addMember(t, Role.RECRUITER).client();
        long doc = indexed(t, JAVA_CV);

        Response r = search(recruiter, "Java");

        assertThat(r.status()).isEqualTo(200);
        assertThat(documentIds(r)).containsExactly(doc);
    }

    // ---------------------------------------------------------------- validación
    @Test
    void rechazaConsultasYLimitesInvalidos() {
        ApiClient admin = app().newTenant().admin();

        assertThat(search(admin, "").status()).isEqualTo(400);
        assertThat(search(admin, "    ").status()).isEqualTo(400);
        assertThat(search(admin, "\u200B\u200B").status()).isEqualTo(400); // solo invisibles: queda vacía
        assertThat(search(admin, "x".repeat(501)).status()).isEqualTo(400);
        assertThat(admin.postJson("/search", "{}").status()).isEqualTo(400);
        assertThat(admin.postJson("/search", obj("query", "Java", "limit", 0)).status()).isEqualTo(400);
        assertThat(admin.postJson("/search", obj("query", "Java", "limit", 21)).status()).isEqualTo(400);
    }

    // ------------------------------------------------------------------ registro
    @Test
    void cadaBusquedaQuedaRegistradaConSuUsuarioYElAuditNoGuardaElTexto() {
        TestApp.Tenant t = app().newTenant();
        indexed(t, JAVA_CV);
        long userId = Long.parseLong(t.admin().get("/auth/me").field("userId"));

        search(t.admin(), "programador Java con nombre Ana Garcia");

        assertThat(jdbc.queryForObject("select count(*) from search_log where organization_id = ?",
                Integer.class, t.organizationId())).isEqualTo(1);
        assertThat(jdbc.queryForObject("""
                select count(*) from search_log
                where organization_id = ? and user_id = ? and result_count = 1
                  and query = 'programador Java con nombre Ana Garcia'
                """, Integer.class, t.organizationId(), userId)).isEqualTo(1);

        String details = jdbc.queryForObject("""
                select details from audit_log
                where organization_id = ? and action = 'SEARCH' order by id desc limit 1
                """, String.class, t.organizationId());
        assertThat(details).isEqualTo("results=1, discarded=0");
        assertThat(jdbc.queryForObject("select count(*) from audit_log where details like '%Garcia%'",
                Integer.class)).isZero();
    }

    @Test
    void unaConsultaRechazadaNoSeRegistra() {
        TestApp.Tenant t = app().newTenant();

        search(t.admin(), "    ");

        assertThat(jdbc.queryForObject("select count(*) from search_log where organization_id = ?",
                Integer.class, t.organizationId())).isZero();
    }

    @Test
    void borrarLaOrganizacionBorraSuRegistroDeBusquedas() {
        TestApp.Tenant t = app().newTenant();
        indexed(t, JAVA_CV);
        search(t.admin(), "Java");
        assertThat(jdbc.queryForObject("select count(*) from search_log where organization_id = ?",
                Integer.class, t.organizationId())).isEqualTo(1);

        jdbc.update("delete from organizations where id = ?", t.organizationId());

        assertThat(jdbc.queryForObject("select count(*) from search_log where organization_id = ?",
                Integer.class, t.organizationId())).isZero();
    }
}