package dev.enekoyranzo.talentfinder.indexing;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

class TextChunkerTest {

    private static final int TARGET = 900;
    private static final int MIN = 200;
    private static final IndexingProperties PROPS = new IndexingProperties(TARGET, 120, MIN, 200_000, 50);

    private final TextChunker chunker = new TextChunker(PROPS);

    /** "w00001 w00002 ... wNNNNN": cada palabra es única y reconocible. */
    private static String words(int n) {
        return IntStream.rangeClosed(1, n).mapToObj(i -> String.format("w%05d", i))
                .collect(Collectors.joining(" "));
    }

    private static List<PageText> one(String text) {
        return List.of(new PageText(1, text));
    }

    private static Set<String> tokens(String text) {
        return new HashSet<>(List.of(text.split("\\s+")));
    }

    // ------------------------------------------------------------- casos simples
    @Test
    void sinTextoNoHayFragmentos() {
        assertThat(chunker.chunk(List.of())).isEmpty();
        assertThat(chunker.chunk(one("   \n  "))).isEmpty();
    }

    @Test
    void unTextoCortoSeQuedaEnUnSoloFragmento() {
        List<TextChunk> chunks = chunker.chunk(one("Ingeniero de software con experiencia en Java"));

        assertThat(chunks).hasSize(1);
        assertThat(chunks.get(0).index()).isZero();
        assertThat(chunks.get(0).page()).isEqualTo(1);
        assertThat(chunks.get(0).content()).isEqualTo("Ingeniero de software con experiencia en Java");
    }

    @Test
    void lasPaginasEnBlancoSeIgnoran() {
        List<TextChunk> chunks = chunker.chunk(List.of(new PageText(1, "  "), new PageText(2, "hola mundo")));

        assertThat(chunks).hasSize(1);
        assertThat(chunks.get(0).page()).isEqualTo(2);
    }

    // ------------------------------------------------------------- textos largos
    @Test
    void unTextoLargoSeParteEnFragmentosDeTamanoAcotadoConIndicesSecuenciales() {
        List<TextChunk> chunks = chunker.chunk(one(words(700)));

        assertThat(chunks.size()).isGreaterThan(3);
        for (int i = 0; i < chunks.size(); i++) {
            assertThat(chunks.get(i).index()).isEqualTo(i);
            assertThat(chunks.get(i).content()).isNotBlank();
            assertThat(chunks.get(i).content().length()).isLessThanOrEqualTo(TARGET + MIN);
        }
    }

    @Test
    void ningunaPalabraSePierdeNiSeCortaPorLaMitad() {
        String text = words(700);
        Set<String> original = tokens(text);

        List<TextChunk> chunks = chunker.chunk(one(text));

        Set<String> seen = new HashSet<>();
        for (TextChunk c : chunks) {
            Set<String> chunkTokens = tokens(c.content());
            assertThat(original).containsAll(chunkTokens); // todo fragmento tiene solo palabras enteras
            seen.addAll(chunkTokens);
        }
        assertThat(seen).containsAll(original); // y entre todos cubren el texto completo
    }

    @Test
    void losFragmentosConsecutivosComparteTextoPorElSolape() {
        List<TextChunk> chunks = chunker.chunk(one(words(700)));

        for (int i = 0; i + 1 < chunks.size(); i++) {
            Set<String> shared = tokens(chunks.get(i).content());
            shared.retainAll(tokens(chunks.get(i + 1).content()));
            assertThat(shared).as("solape entre %d y %d", i, i + 1).isNotEmpty();
        }
    }

    @Test
    void prefiereCortarEnLosLimitesDeParrafo() {
        // Cada párrafo tiene ~398 caracteres: caben dos en la ventana de 900.
        String p1 = "Parrafo1 " + "dato ".repeat(78).strip();
        String p2 = "Parrafo2 " + "dato ".repeat(78).strip();
        String p3 = "Parrafo3 " + "dato ".repeat(78).strip();
        String p4 = "Parrafo4 " + "dato ".repeat(78).strip();

        List<TextChunk> chunks = chunker.chunk(one(String.join("\n\n", p1, p2, p3, p4)));

        String first = chunks.get(0).content();
        assertThat(first).contains("Parrafo1").contains("Parrafo2").doesNotContain("Parrafo3");
        assertThat(first).isEqualTo(p1 + "\n\n" + p2); // termina exactamente en el límite del párrafo
    }

    @Test
    void unaColaPequenaNoGeneraUnFragmentoDuplicado() {
        // ~1000 caracteres: el sobrante tras el primer corte es menor que el mínimo, así que se absorbe.
        String text = "dato ".repeat(200).strip();

        List<TextChunk> chunks = chunker.chunk(one(text));

        assertThat(chunks).hasSize(1);
        assertThat(chunks.get(0).content()).isEqualTo(text);
    }

    // ----------------------------------------------------------------- páginas
    @Test
    void cadaFragmentoRecuerdaLaPaginaDondeEmpieza() {
        String page = "dato ".repeat(200).strip(); // ~1000 caracteres por página

        List<TextChunk> chunks = chunker.chunk(List.of(
                new PageText(1, page), new PageText(2, page), new PageText(3, page)));

        List<Integer> pages = chunks.stream().map(TextChunk::page).toList();
        assertThat(pages.get(0)).isEqualTo(1);
        assertThat(pages).isSorted();
        assertThat(new HashSet<>(pages)).containsExactlyInAnyOrder(1, 2, 3);
    }

    @Test
    void respetaLosNumerosDePaginaOriginalesAunqueFalteAlguna() {
        List<TextChunk> chunks = chunker.chunk(List.of(new PageText(2, "primera"), new PageText(5, "quinta")));

        assertThat(chunks).hasSize(1);
        assertThat(chunks.get(0).page()).isEqualTo(2);
    }

    // ------------------------------------------------------------ casos límite
    @Test
    void unaPalabraGigantePerLaQueNoHaySeparadoresSeCortaYTermina() {
        List<TextChunk> chunks = assertTimeoutPreemptively(Duration.ofSeconds(5),
                () -> chunker.chunk(one("a".repeat(3000))));

        assertThat(chunks.size()).isGreaterThanOrEqualTo(3);
        assertThat(chunks).allSatisfy(c -> assertThat(c.content().length()).isLessThanOrEqualTo(TARGET + MIN));
    }

    @Test
    void nuncaParteUnEmojiPorLaMitad() {
        // El prefijo desalinea los pares sustitutos: un corte ingenuo caería en medio de uno.
        String text = "x" + "😀".repeat(1500);

        List<TextChunk> chunks = chunker.chunk(one(text));

        assertThat(chunks.size()).isGreaterThan(1);
        for (TextChunk c : chunks) {
            String roundTrip = new String(c.content().getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8);
            assertThat(roundTrip).as("fragmento %d con un surrogate suelto", c.index()).isEqualTo(c.content());
        }
    }

    @Test
    void esDeterminista() {
        String text = words(500);

        assertThat(chunker.chunk(one(text))).isEqualTo(chunker.chunk(one(text)));
    }

    // ------------------------------------------------------------- configuración
    @Test
    void rechazaUnaConfiguracionIncoherente() {
        assertThatThrownBy(() -> new IndexingProperties(900, 500, 200, 200_000, 50))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new IndexingProperties(900, 100, 600, 200_000, 50))
                .isInstanceOf(IllegalArgumentException.class);
    }
}