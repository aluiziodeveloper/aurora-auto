package br.com.aurora.knowledge.domain;

import java.net.URI;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import org.jspecify.annotations.Nullable;

/**
 * Where a claim of an answer comes from: one passage of the corpus, as the policyholder can find it.
 *
 * @param page the page where the section starts; null for a document without pages
 * @param source where the document was downloaded from; null for the documents the Aurora writes
 * @param appliesFrom the day from which the document applies to the contracts
 */
public record Citation(
        String title,
        String version,
        String section,
        @Nullable Integer page,
        @Nullable URI source,
        LocalDate appliesFrom) {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    /** The citation as the answer shows it: "<title>, <section>, p. <page> (<version>, vale a partir de <day>)". */
    public String label() {
        return title + ", " + section + (page == null ? "" : ", p. " + page) + " (" + version + ", vale a partir de "
                + DAY.format(appliesFrom) + ")";
    }
}
