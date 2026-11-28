package dev.enekoyranzo.talentfinder.indexing;

import org.junit.jupiter.api.Test;

import java.text.Normalizer;

import static org.assertj.core.api.Assertions.assertThat;

class TextNormalizerTest {

    @Test
    void nuloOVacioDanCadenaVacia() {
        assertThat(TextNormalizer.normalize(null)).isEmpty();
        assertThat(TextNormalizer.normalize("")).isEmpty();
        assertThat(TextNormalizer.normalize("   \n \t ")).isEmpty();
    }

    @Test
    void eliminaElCaracterNuloQuePostgreSqlRechaza() {
        assertThat(TextNormalizer.normalize("a\u0000b")).isEqualTo("ab");
    }

    @Test
    void eliminaCaracteresDeControlPeroConservaSaltosDeLinea() {
        assertThat(TextNormalizer.normalize("hola\u0007\u0001 mundo\nsegunda")).isEqualTo("hola mundo\nsegunda");
    }

    @Test
    void unificaLosSaltosDeLinea() {
        assertThat(TextNormalizer.normalize("uno\r\ndos\rtres\u2028cuatro")).isEqualTo("uno\ndos\ntres\ncuatro");
    }

    @Test
    void colapsaEspaciosYTabuladores() {
        assertThat(TextNormalizer.normalize("  muchos    espacios \t aquí  ")).isEqualTo("muchos espacios aquí");
        assertThat(TextNormalizer.normalize("a\u00A0b")).isEqualTo("a b");
    }

    @Test
    void limpiaLosEspaciosAlrededorDeLosSaltosDeLinea() {
        assertThat(TextNormalizer.normalize("línea1 \n línea2")).isEqualTo("línea1\nlínea2");
    }

    @Test
    void limitaLasLineasEnBlancoSeguidasADos() {
        assertThat(TextNormalizer.normalize("a\n\n\n\n\nb")).isEqualTo("a\n\nb");
    }

    @Test
    void deshaceLasLigadurasParaQueLaBusquedaFuncione() {
        assertThat(TextNormalizer.normalize("o\uFB01cina e\uFB01ciente")).isEqualTo("oficina eficiente");
    }

    @Test
    void componeLosAcentosDescompuestos() {
        assertThat(TextNormalizer.normalize("cancio\u0301n")).isEqualTo("canci\u00F3n");
    }

    @Test
    void conservaAcentosYEnies() {
        assertThat(TextNormalizer.normalize("Diseño de aplicaciones: gestión y formación"))
                .isEqualTo("Diseño de aplicaciones: gestión y formación");
    }

    @Test
    void eliminaInvisiblesDeFormatoYElCaracterDeSustitucion() {
        assertThat(TextNormalizer.normalize("a\u200Bb\u00ADc\uFEFFd\uFFFDe")).isEqualTo("abcde");
    }
}