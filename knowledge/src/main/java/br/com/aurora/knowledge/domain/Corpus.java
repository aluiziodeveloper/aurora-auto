package br.com.aurora.knowledge.domain;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/** The documents the Aurora answers from: only what the manifest declares, at the version it declares. */
public record Corpus(List<CorpusDocument> documents) {

    public Corpus {
        documents = List.copyOf(documents);
        Set<String> ids = new HashSet<>();
        Set<String> files = new HashSet<>();
        for (CorpusDocument document : documents) {
            if (!ids.add(document.id())) {
                throw new IllegalArgumentException("two documents with the id " + document.id());
            }
            if (!files.add(document.file())) {
                throw new IllegalArgumentException("two documents with the file " + document.file());
            }
        }
    }

    /**
     * What is wrong between the manifest and the files of the corpus folder.
     *
     * @param files every file of the corpus folder, by its path relative to the folder
     * @return one line per problem, sorted; empty when the folder is exactly what the manifest declares
     */
    public List<String> problems(Map<String, byte[]> files) {
        List<String> problems = new ArrayList<>();
        Set<String> declared = new HashSet<>();
        for (CorpusDocument document : documents) {
            declared.add(document.file());
            byte[] content = files.get(document.file());
            if (content == null) {
                problems.add("missing: " + document.file() + " (" + document.id() + ")");
                continue;
            }
            String actual = sha256(content);
            if (!actual.equals(document.sha256())) {
                // Another text under the same version would answer with words nobody checked.
                problems.add("changed: " + document.file() + " has sha256 " + actual + ", the manifest says "
                        + document.sha256() + " (" + document.id() + " " + document.version()
                        + "); a new text is a new version");
            }
        }
        for (String file : new TreeSet<>(files.keySet())) {
            if (!declared.contains(file)) {
                problems.add("not declared: " + file + "; only what corpus.json lists enters the corpus");
            }
        }
        return problems.stream().sorted().toList();
    }

    static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("every JVM has SHA-256", e);
        }
    }
}
