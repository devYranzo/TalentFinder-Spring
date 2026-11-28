package dev.enekoyranzo.talentfinder.indexing;

/** Un fragmento de texto: posición en el documento, página donde empieza y contenido. */
public record TextChunk(int index, int page, String content) {
}