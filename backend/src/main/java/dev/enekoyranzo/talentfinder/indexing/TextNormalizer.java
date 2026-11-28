package dev.enekoyranzo.talentfinder.indexing;

import java.text.Normalizer;

/** Limpia el texto extraído de un PDF antes de trocearlo y calcular sus vectores. */
public final class TextNormalizer {

    private TextNormalizer() {
    }

    public static String normalize(String raw) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }

        // NFKC: compone acentos descompuestos y deshace ligaduras (ﬁ -> fi), que PDFBox suele devolver.
        String s = Normalizer.normalize(raw, Normalizer.Form.NFKC);

        s = s.replace("\r\n", "\n")
                .replace('\r', '\n')
                .replace('\u2028', '\n')
                .replace('\u2029', '\n');

        // Fuera caracteres de control (incluido el nulo, que PostgreSQL rechaza), salvo salto de línea y tabulador.
        s = s.replaceAll("[\\p{Cc}&&[^\\n\\t]]", "");
        // Fuera invisibles de formato (ancho cero, guion blando, BOM...) y el carácter de sustitución.
        s = s.replaceAll("\\p{Cf}", "").replace("\uFFFD", "");

        s = s.replaceAll("[ \\t]+", " ");
        s = s.replaceAll(" ?\\n ?", "\n");
        s = s.replaceAll("\\n{3,}", "\n\n");

        return s.strip();
    }
}