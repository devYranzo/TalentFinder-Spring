package dev.enekoyranzo.talentfinder.indexing;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PdfTextExtractorTest {

    private static final IndexingProperties PROPS = new IndexingProperties(900, 120, 200, 200_000, 50);

    private final PdfTextExtractor extractor = new PdfTextExtractor(PROPS);

    /** Un PDF con una línea de texto por página. Una cadena vacía o nula crea una página en blanco. */
    private static byte[] pdf(String... pageTexts) throws IOException {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDType1Font font = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            for (String text : pageTexts) {
                PDPage page = new PDPage();
                doc.addPage(page);
                if (text != null && !text.isEmpty()) {
                    try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                        cs.beginText();
                        cs.setFont(font, 12);
                        cs.newLineAtOffset(50, 700);
                        cs.showText(text);
                        cs.endText();
                    }
                }
            }
            doc.save(out);
            return out.toByteArray();
        }
    }

    private void assertCode(byte[] content, String expectedCode) {
        assertThatThrownBy(() -> extractor.extract(content))
                .isInstanceOfSatisfying(ExtractionException.class,
                        e -> assertThat(e.getCode()).isEqualTo(expectedCode));
    }

    // ------------------------------------------------------------------ éxito
    @Test
    void extraeElTextoDeCadaPaginaConSuNumero() throws IOException {
        byte[] content = pdf("Ingeniero backend con experiencia en Java y Spring Boot",
                "Formacion en administracion de sistemas y bases de datos");

        List<PageText> pages = extractor.extract(content);

        assertThat(pages).hasSize(2);
        assertThat(pages.get(0).page()).isEqualTo(1);
        assertThat(pages.get(0).text()).contains("Java").contains("Spring Boot");
        assertThat(pages.get(1).page()).isEqualTo(2);
        assertThat(pages.get(1).text()).contains("administracion");
    }

    @Test
    void conservaAcentosYEnies() throws IOException {
        byte[] content = pdf("Ingeniero de software con experiencia en gestión de proyectos y diseño");

        assertThat(extractor.extract(content).get(0).text()).contains("gestión").contains("diseño");
    }

    @Test
    void laPaginaEnBlancoNoApareceEnElResultado() throws IOException {
        byte[] content = pdf("Desarrollador con experiencia en Java y bases de datos relacionales", "");

        List<PageText> pages = extractor.extract(content);

        assertThat(pages).extracting(PageText::page).containsExactly(1);
    }

    @Test
    void elTextoExtraidoNoContieneCaracteresDeControl() throws IOException {
        byte[] content = pdf("Desarrollador con experiencia en Java y bases de datos relacionales");

        String text = extractor.extract(content).get(0).text();

        assertThat(text.chars().noneMatch(c -> c == 0 || (Character.isISOControl(c) && c != '\n' && c != '\t')))
                .isTrue();
    }

    // ----------------------------------------------------------------- rechazos
    @Test
    void unPdfSinTextoDaNoText() throws IOException {
        assertCode(pdf("", ""), "NO_TEXT");
    }

    @Test
    void unPdfConSoloUnNumeroDePaginaDaNoText() throws IOException {
        assertCode(pdf("1"), "NO_TEXT");
    }

    @Test
    void loQueNoEsUnPdfDaExtractionFailed() {
        assertCode("esto no es un pdf".getBytes(StandardCharsets.UTF_8), "EXTRACTION_FAILED");
    }

    @Test
    void unPdfCifradoDaEncrypted() throws IOException {
        byte[] content;
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            doc.addPage(new PDPage());
            StandardProtectionPolicy policy =
                    new StandardProtectionPolicy("propietario", "usuario", new AccessPermission());
            policy.setEncryptionKeyLength(128);
            doc.protect(policy);
            doc.save(out);
            content = out.toByteArray();
        }

        assertCode(content, "ENCRYPTED");
    }

    @Test
    void demasiadasPaginasDaTooManyPages() throws IOException {
        PdfTextExtractor small = new PdfTextExtractor(new IndexingProperties(900, 120, 200, 200_000, 2));
        byte[] content = pdf("pagina uno con bastante texto util", "pagina dos con bastante texto util",
                "pagina tres con bastante texto util");

        assertThatThrownBy(() -> small.extract(content))
                .isInstanceOfSatisfying(ExtractionException.class,
                        e -> assertThat(e.getCode()).isEqualTo("TOO_MANY_PAGES"));
    }

    @Test
    void demasiadoTextoFallaEnLugarDeTruncarYNoRevelaElContenido() throws IOException {
        PdfTextExtractor small = new PdfTextExtractor(new IndexingProperties(900, 120, 200, 1000, 50));
        byte[] content = pdf("palabra ".repeat(150)); // ~1200 caracteres

        assertThatThrownBy(() -> small.extract(content))
                .isInstanceOfSatisfying(ExtractionException.class, e -> {
                    assertThat(e.getCode()).isEqualTo("TOO_MUCH_TEXT");
                    assertThat(e.getMessage()).doesNotContain("palabra");
                });
    }

    // ------------------------------------------------ de extremo a extremo (sin BD)
    @Test
    void extraerYTrocearUnPdfDeVariasPaginasDaFragmentosCoherentes() throws IOException {
        String line = "experiencia en Java y Spring con bases de datos relacionales ".repeat(20);
        byte[] content = pdf(line, line, line);

        List<PageText> pages = extractor.extract(content);
        List<TextChunk> chunks = new TextChunker(PROPS).chunk(pages);

        assertThat(chunks.size()).isGreaterThanOrEqualTo(3);
        assertThat(chunks).allSatisfy(c -> {
            assertThat(c.content()).isNotBlank();
            assertThat(c.content().length()).isLessThanOrEqualTo(1100);
            assertThat(c.page()).isBetween(1, 3);
        });
        assertThat(chunks).extracting(TextChunk::page).isSorted();
        assertThat(chunks).extracting(TextChunk::index)
                .containsExactlyElementsOf(java.util.stream.IntStream.range(0, chunks.size()).boxed().toList());
    }
}