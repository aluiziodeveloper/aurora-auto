package br.com.aurora.knowledge.domain;

/**
 * Where a passage is in the corpus: the document and the section, as the metadata of the index carry them.
 *
 * @param section the article or the clause, as {@link Passage#section()}
 */
public record PassageRef(String documentId, String section) {}
