package dev.enekoyranzo.talentfinder.indexing;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Parte el texto de un documento en fragmentos de tamaño similar, cortando en límites naturales
 * (párrafo, línea, frase, palabra) y repitiendo un poco de texto entre fragmentos consecutivos.
 * Es una función pura: la misma entrada da siempre el mismo resultado.
 */
@Component
public class TextChunker {

    private final int target;
    private final int overlap;
    private final int minChunk;

    public TextChunker(IndexingProperties props) {
        this.target = props.chunkSize();
        this.overlap = props.chunkOverlap();
        this.minChunk = props.minChunkSize();
    }

    public List<TextChunk> chunk(List<PageText> pages) {
        // Se une el texto de todas las páginas (separadas por una línea en blanco) y se recuerda
        // en qué posición empieza cada una, para atribuir a cada fragmento la página donde empieza.
        StringBuilder all = new StringBuilder();
        List<int[]> pageStarts = new ArrayList<>(); // {posición, página}
        for (PageText p : pages) {
            if (p.text() == null || p.text().isBlank()) {
                continue;
            }
            if (!all.isEmpty()) {
                all.append("\n\n");
            }
            pageStarts.add(new int[]{all.length(), p.page()});
            all.append(p.text());
        }

        String text = all.toString();
        List<TextChunk> out = new ArrayList<>();
        if (text.isEmpty()) {
            return out;
        }

        int start = 0;
        int lastStart = 0; // dónde empezó el último fragmento guardado
        int prevEnd = 0;   // dónde terminó

        while (start < text.length()) {
            int hardEnd = Math.min(start + target, text.length());
            boolean last = hardEnd == text.length();
            int end = last ? hardEnd : cutPoint(text, start, hardEnd);

            // Una cola con poco texto nuevo repetiría casi todo lo anterior: se añade al fragmento previo.
            if (last && !out.isEmpty() && (end - prevEnd) < minChunk) {
                TextChunk prev = out.remove(out.size() - 1);
                out.add(new TextChunk(prev.index(), prev.page(), text.substring(lastStart, end).strip()));
                break;
            }

            String raw = text.substring(start, end);
            String content = raw.strip();
            if (!content.isEmpty()) {
                int contentStart = start + (raw.length() - raw.stripLeading().length());
                out.add(new TextChunk(out.size(), pageAt(pageStarts, contentStart), content));
                lastStart = start;
                prevEnd = end;
            }

            if (end >= text.length()) {
                break;
            }
            int next = alignToWordStart(text, Math.max(end - overlap, start + 1), end);
            start = next > start ? next : end; // siempre avanza
        }
        return out;
    }

    /** Elige dónde cortar entre la mitad de la ventana y su final, prefiriendo límites naturales. */
    private int cutPoint(String text, int start, int hardEnd) {
        // No se parte un par sustituto (emoji, etc.) por la mitad.
        if (hardEnd < text.length() && Character.isLowSurrogate(text.charAt(hardEnd))) {
            hardEnd--;
        }
        int lowerBound = start + (hardEnd - start) / 2;

        int idx = text.lastIndexOf("\n\n", hardEnd - 2);
        if (idx >= lowerBound) {
            return idx + 2;
        }
        idx = text.lastIndexOf('\n', hardEnd - 1);
        if (idx >= lowerBound) {
            return idx + 1;
        }
        for (int i = hardEnd - 1; i >= lowerBound; i--) {
            char c = text.charAt(i);
            if ((c == '.' || c == '!' || c == '?')
                    && i + 1 < text.length() && Character.isWhitespace(text.charAt(i + 1))) {
                return i + 1;
            }
        }
        for (int i = hardEnd - 1; i >= lowerBound; i--) {
            if (Character.isWhitespace(text.charAt(i))) {
                return i;
            }
        }
        return hardEnd; // texto sin separadores: corte duro
    }

    /** Desplaza una posición al inicio de la siguiente palabra, sin pasar de "limit". */
    private static int alignToWordStart(String text, int pos, int limit) {
        if (pos <= 0) {
            return 0;
        }
        if (pos >= limit) {
            return limit;
        }
        if (Character.isWhitespace(text.charAt(pos - 1))) {
            return pos;
        }
        int i = pos;
        while (i < limit && !Character.isWhitespace(text.charAt(i))) {
            i++;
        }
        while (i < limit && Character.isWhitespace(text.charAt(i))) {
            i++;
        }
        return i;
    }

    private static int pageAt(List<int[]> pageStarts, int offset) {
        int page = pageStarts.get(0)[1];
        for (int[] ps : pageStarts) {
            if (ps[0] <= offset) {
                page = ps[1];
            } else {
                break;
            }
        }
        return page;
    }
}