package br.com.aurora.knowledge.domain;

import org.jspecify.annotations.Nullable;

/**
 * A piece of a corpus document, the unit the index stores and the answer cites.
 *
 * @param section the article or the clause, as the document names it ("Art. 43", "Cláusula 17. …")
 * @param page the page where the section starts; null for a document without pages
 */
public record Passage(
        String documentId,
        String version,
        String section,
        @Nullable Integer page,
        String text) {

    public Passage {
        if (section.isBlank() || text.isBlank()) {
            throw new IllegalArgumentException("a passage has a section and a text: " + documentId);
        }
    }
}
