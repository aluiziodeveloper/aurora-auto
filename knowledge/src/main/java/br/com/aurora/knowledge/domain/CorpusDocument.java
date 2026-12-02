package br.com.aurora.knowledge.domain;

import java.net.URI;
import java.time.LocalDate;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * A document of the corpus, as the manifest declares it.
 *
 * @param id stable name of the document, the same in every version
 * @param version the version of the text; a new text is a new version
 * @param appliesFrom the day from which the document applies to the contracts, as the document itself says
 * @param file path of the file, relative to the corpus folder
 * @param source where the file was downloaded from; null for the documents the Aurora writes
 * @param checkedOn the day someone checked this version is the one in force
 * @param sha256 the hash of the file, in lowercase hexadecimal
 */
public record CorpusDocument(
        String id,
        String title,
        String publisher,
        String version,
        LocalDate appliesFrom,
        String file,
        @Nullable URI source,
        LocalDate checkedOn,
        String sha256) {

    private static final Pattern ID = Pattern.compile("[a-z0-9]+(-[a-z0-9]+)*");
    private static final Pattern SHA256 = Pattern.compile("[0-9a-f]{64}");

    public CorpusDocument {
        if (!ID.matcher(id).matches()) {
            throw new IllegalArgumentException("the id is lowercase words joined by hyphens: " + id);
        }
        if (title.isBlank() || publisher.isBlank() || version.isBlank()) {
            throw new IllegalArgumentException("a document has a title, a publisher and a version: " + id);
        }
        // The file stays inside the corpus folder.
        if (file.isBlank() || file.startsWith("/") || file.contains("..") || file.contains("\\")) {
            throw new IllegalArgumentException("the file is a path inside the corpus folder: " + file);
        }
        if (!SHA256.matcher(sha256).matches()) {
            throw new IllegalArgumentException("the sha256 has 64 lowercase hexadecimal digits: " + id);
        }
    }
}
