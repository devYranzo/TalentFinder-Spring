package dev.enekoyranzo.talentfinder.search;

import dev.enekoyranzo.talentfinder.indexing.IndexingService;
import dev.enekoyranzo.talentfinder.support.AbstractIntegrationTest;
import dev.enekoyranzo.talentfinder.support.ApiClient;
import dev.enekoyranzo.talentfinder.support.ApiClient.Response;
import dev.enekoyranzo.talentfinder.support.TestApp;
import dev.enekoyranzo.talentfinder.support.TestPdfs;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static dev.enekoyranzo.talentfinder.support.ApiClient.obj;
import static org.assertj.core.api.Assertions.assertThat;

@TestPropertySource(properties = {
        "app.search.min-score=0.5",
        "app.search.max-gap=1"
})
class SearchThresholdIntegrationTest extends AbstractIntegrationTest {

    private static final String JAVA_CV =
            "Desarrollador backend con experiencia en Java, Spring y PostgreSQL. Diseño de APIs REST y microservicios. ";
    private static final String COOK_CV =
            "Cocinero de restaurante especializado en cocina mediterranea, pescados y arroces. Gestion de cocina y compras. ";

    @Autowired
    IndexingService indexing;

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

    @Test
    void unUnicoCvSinRelacionConLaConsultaNoSeDevuelveYSeCuentaComoDescartado() {
        TestApp.Tenant t = app().newTenant();
        indexed(t, COOK_CV);

        Response r = search(t.admin(), JAVA_CV);

        assertThat(r.status()).isEqualTo(200);
        assertThat(documentIds(r)).isEmpty();
        assertThat(r.field("discarded")).isEqualTo("1");
    }

    @Test
    void conVariosCvsSoloSobrevivenLosQueSuperanElUmbral() {
        TestApp.Tenant t = app().newTenant();
        long cook = indexed(t, COOK_CV);
        long java = indexed(t, JAVA_CV);

        Response r = search(t.admin(), JAVA_CV);

        assertThat(documentIds(r)).containsExactly(java).doesNotContain(cook);
        assertThat(r.field("discarded")).isEqualTo("1");
    }

    @Test
    void elRegistroGuardaLosResultadosDevueltosNoLosEncontradosYElAuditLosDescartados() {
        TestApp.Tenant t = app().newTenant();
        indexed(t, COOK_CV);

        search(t.admin(), JAVA_CV);

        assertThat(jdbc.queryForObject(
                "select result_count from search_log where organization_id = ?",
                Integer.class, t.organizationId())).isZero();
        assertThat(jdbc.queryForObject("""
                select details from audit_log
                where organization_id = ? and action = 'SEARCH' order by id desc limit 1
                """, String.class, t.organizationId())).isEqualTo("results=0, discarded=1");
    }
}