package br.com.aurora.knowledge.adapters.springai;

import static java.nio.charset.StandardCharsets.UTF_8;

import br.com.aurora.knowledge.adapters.pdfbox.PdfPages;
import br.com.aurora.knowledge.domain.AccessPolicy;
import br.com.aurora.knowledge.domain.Corpus;
import br.com.aurora.knowledge.domain.CorpusDocument;
import br.com.aurora.knowledge.domain.Passage;
import br.com.aurora.knowledge.domain.Passages;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.ai.document.Document;

/** The ETL of the corpus: each file read, split into passages, and turned into a Spring AI document with metadata. */
public final class CorpusDocuments {

    /** The metadata key with who reads a passage (RN03): {@link AccessPolicy#PUBLIC} or one policy. */
    public static final String READER = "reader";

    /** The metadata key with the day from which the document applies to the contracts, as an ISO date. */
    public static final String APPLIES_FROM = "applies_from";

    private CorpusDocuments() {}

    /**
     * @param files the files of the corpus folder, as the corpus checked them
     */
    public static List<Document> of(Corpus corpus, Map<String, byte[]> files) {
        List<Document> documents = new ArrayList<>();
        for (CorpusDocument document : corpus.documents()) {
            byte[] content = Objects.requireNonNull(files.get(document.file()), document.file());
            List<Passage> passages = document.file().endsWith(".md")
                    ? Passages.byClause(document, new String(content, UTF_8))
                    : Passages.byArticle(document, PdfPages.of(content));
            for (Passage passage : passages) {
                documents.add(toDocument(document, passage));
            }
        }
        return documents;
    }

    static Document toDocument(CorpusDocument document, Passage passage) {
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("document_id", document.id());
        metadata.put("version", document.version());
        metadata.put(APPLIES_FROM, document.appliesFrom().toString());
        metadata.put("title", document.title());
        metadata.put("publisher", document.publisher());
        metadata.put("section", passage.section());
        // RN03: the corpus holds no document of a person (D58); every passage of it is read by everyone.
        metadata.put(READER, AccessPolicy.PUBLIC);
        if (passage.page() != null) {
            metadata.put("page", passage.page());
        }
        if (document.source() != null) {
            metadata.put("source", document.source().toString());
        }
        return Document.builder()
                .id(idOf(passage))
                .text(passage.text())
                .metadata(metadata)
                .build();
    }

    // The same passage of the same version gets the same id on every run, so indexing again replaces it (lesson 09-06).
    static String idOf(Passage passage) {
        String key = passage.documentId() + "|" + passage.version() + "|" + passage.section();
        return UUID.nameUUIDFromBytes(key.getBytes(UTF_8)).toString();
    }
}
