package dev.enekoyranzo.talentfinder.indexing;

import dev.enekoyranzo.talentfinder.support.AbstractIntegrationTest;
import dev.enekoyranzo.talentfinder.support.TestApp;
import dev.enekoyranzo.talentfinder.support.TestPdfs;
import org.junit.jupiter.api.Test;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

@TestPropertySource(properties = {
        "app.indexing.worker.enabled=true",
        "app.indexing.worker.poll-interval-ms=500"
})
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class IndexingWorkerIntegrationTest extends AbstractIntegrationTest {

    private static final String SENTENCE = "Analista de datos con experiencia en Python, SQL y visualización de resultados. ";

    private String status(long doc) {
        return jdbc.queryForObject("select index_status from documents where id = ?", String.class, doc);
    }

    @Test
    void elTrabajadorIndexaSoloLosDocumentosPendientes() {
        TestApp.Tenant t = app().newTenant();
        long withText = t.admin().upload("/documents", "cv.pdf",
                TestPdfs.withText(SENTENCE.repeat(8)), null).id();
        long blank = app().uploadPdf(t.admin(), null);

        await().atMost(Duration.ofSeconds(60)).pollInterval(Duration.ofMillis(250)).untilAsserted(() -> {
            assertThat(status(withText)).isEqualTo("INDEXED");
            assertThat(status(blank)).isEqualTo("FAILED");
        });

        assertThat(jdbc.queryForObject("select index_error from documents where id = ?", String.class, blank))
                .isEqualTo("NO_TEXT");
        assertThat(jdbc.queryForObject("select count(*) from document_chunks where document_id = ?",
                Integer.class, withText)).isPositive();
        assertThat(t.admin().get("/documents").body()).contains("INDEXED").contains("FAILED");
    }

    @Test
    void unDocumentoReindexadoPorLaApiVuelveAIndexarse() {
        TestApp.Tenant t = app().newTenant();
        long doc = t.admin().upload("/documents", "cv.pdf", TestPdfs.withText(SENTENCE.repeat(8)), null).id();
        await().atMost(Duration.ofSeconds(60)).untilAsserted(() -> assertThat(status(doc)).isEqualTo("INDEXED"));
        Long firstIndexedAt = jdbc.queryForObject(
                "select extract(epoch from indexed_at)::bigint from documents where id = ?", Long.class, doc);

        assertThat(t.admin().post("/indexing/documents/" + doc).status()).isEqualTo(202);

        await().atMost(Duration.ofSeconds(60)).untilAsserted(() -> {
            assertThat(status(doc)).isEqualTo("INDEXED");
            Long again = jdbc.queryForObject(
                    "select extract(epoch from indexed_at)::bigint from documents where id = ?", Long.class, doc);
            assertThat(again).isGreaterThanOrEqualTo(firstIndexedAt);
        });
    }
}