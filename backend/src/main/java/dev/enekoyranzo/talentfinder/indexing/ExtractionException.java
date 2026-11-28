package dev.enekoyranzo.talentfinder.indexing;

/**
 * No se pudo extraer texto utilizable de un documento. El código es estable y se guarda en
 * documents.index_error; el mensaje nunca incluye contenido del documento.
 */
public class ExtractionException extends RuntimeException {

    private final String code;

    public ExtractionException(String code) {
        super("No se pudo extraer el texto del documento (" + code + ").");
        this.code = code;
    }

    public ExtractionException(String code, Throwable cause) {
        super("No se pudo extraer el texto del documento (" + code + ").", cause);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}