package dev.enekoyranzo.talentfinder.search;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SearchThresholdTest {

    private static SearchStore.Row row(long id, double score) {
        return new SearchStore.Row(id, "cv-" + id + ".pdf", null, 1, score, "texto");
    }

    private static List<Long> ids(List<SearchStore.Row> rows) {
        return rows.stream().map(SearchStore.Row::documentId).toList();
    }

    @Test
    void sinFilasDevuelveVacio() {
        assertThat(SearchService.applyThresholds(List.of(), 0.85, 0.08)).isEmpty();
    }

    @Test
    void conUmbralesDesactivadosSeConservaTodo() {
        List<SearchStore.Row> rows = List.of(row(1, 0.9), row(2, 0.5), row(3, 0.1));

        assertThat(ids(SearchService.applyThresholds(rows, 0.0, 1.0))).containsExactly(1L, 2L, 3L);
    }

    @Test
    void elUmbralAbsolutoDescartaUnUnicoResultadoIrrelevante() {
        // El caso real: un solo CV, sin relación con la consulta, con 0,8255.
        List<SearchStore.Row> rows = List.of(row(1, 0.8255));

        assertThat(SearchService.applyThresholds(rows, 0.85, 1.0)).isEmpty();
    }

    @Test
    void elUmbralAbsolutoEsInclusivo() {
        List<SearchStore.Row> rows = List.of(row(1, 0.85));

        assertThat(ids(SearchService.applyThresholds(rows, 0.85, 1.0))).containsExactly(1L);
    }

    @Test
    void elMargenRelativoDescartaLosQueQuedanLejosDelMejor() {
        List<SearchStore.Row> rows = List.of(row(1, 0.95), row(2, 0.92), row(3, 0.80));

        assertThat(ids(SearchService.applyThresholds(rows, 0.0, 0.08))).containsExactly(1L, 2L);
    }

    @Test
    void conLosDosFiltrosPrevaleceElMasEstricto() {
        List<SearchStore.Row> rows = List.of(row(1, 0.88), row(2, 0.86), row(3, 0.84));

        // Suelo absoluto 0,85 y suelo relativo 0,88 - 0,08 = 0,80: manda el absoluto.
        assertThat(ids(SearchService.applyThresholds(rows, 0.85, 0.08))).containsExactly(1L, 2L);
        // Suelo absoluto 0,70 y suelo relativo 0,88 - 0,01 = 0,87: manda el relativo.
        assertThat(ids(SearchService.applyThresholds(rows, 0.70, 0.01))).containsExactly(1L);
    }

    @Test
    void siElMejorNoLlegaAlUmbralNoQuedaNinguno() {
        List<SearchStore.Row> rows = List.of(row(1, 0.80), row(2, 0.79));

        assertThat(SearchService.applyThresholds(rows, 0.85, 0.08)).isEmpty();
    }
}