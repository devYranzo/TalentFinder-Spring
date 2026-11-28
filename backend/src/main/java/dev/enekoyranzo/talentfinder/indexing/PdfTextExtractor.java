package dev.enekoyranzo.talentfinder.indexing;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Extrae el texto de un PDF, página a página. No ejecuta ni renderiza nada.
 *
 * Los PDFs llegan ya validados al subirse (tamaño, páginas, cifrado), pero aquí se repiten los
 * límites porque este código no debe depender de que otro los haya comprobado antes.
 * Limitación conocida: PDFBox no se puede interrumpir a mitad de un documento; el límite de tiempo
 * y de memoria lo pondrá el proceso que lo llame.
 */
@Component
public class PdfTextExtractor {

    /** Menos letras y dígitos que esto en el documento = no hay texto (PDF escaneado o solo imágenes). */
    private static final int MIN_MEANINGFUL_CHARS = 30;

    private final IndexingProperties props;

    public PdfTextExtractor(IndexingProperties props) {
        this.props = props;
    }

    public List<PageText> extract(byte[] pdf) {
        List<PageText> pages = new ArrayList<>();
        long totalChars = 0;
        long meaningful = 0;

        try (PDDocument doc = Loader.loadPDF(pdf)) {
            if (doc.isEncrypted()) {
                throw new ExtractionException("ENCRYPTED");
            }
            int pageCount = doc.getNumberOfPages();
            if (pageCount > props.maxPages()) {
                throw new ExtractionException("TOO_MANY_PAGES");
            }

            PDFTextStripper stripper = new PDFTextStripper();
            for (int p = 1; p <= pageCount; p++) {
                stripper.setStartPage(p);
                stripper.setEndPage(p);
                String text = TextNormalizer.normalize(stripper.getText(doc));
                if (text.isEmpty()) {
                    continue;
                }

                totalChars += text.length();
                if (totalChars > props.maxCharsPerDocument()) {
                    throw new ExtractionException("TOO_MUCH_TEXT");
                }
                meaningful += text.chars().filter(Character::isLetterOrDigit).count();
                pages.add(new PageText(p, text));
            }
        } catch (InvalidPasswordException e) {
            throw new ExtractionException("ENCRYPTED", e);
        } catch (IOException e) {
            throw new ExtractionException("EXTRACTION_FAILED", e);
        }

        if (meaningful < MIN_MEANINGFUL_CHARS) {
            throw new ExtractionException("NO_TEXT");
        }
        return pages;
    }
}