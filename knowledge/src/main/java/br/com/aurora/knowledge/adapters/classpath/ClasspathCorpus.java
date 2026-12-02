package br.com.aurora.knowledge.adapters.classpath;

import br.com.aurora.knowledge.domain.Corpus;
import br.com.aurora.knowledge.domain.CorpusDocument;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.jspecify.annotations.Nullable;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import tools.jackson.databind.json.JsonMapper;

/** The corpus shipped in the jar: the manifest, corpus.json, and the files of the corpus folder. */
public final class ClasspathCorpus {

    static final String MANIFEST = "corpus/corpus.json";

    private ClasspathCorpus() {}

    /** The manifest: what enters the corpus, at which version. */
    public static Corpus manifest() {
        try (InputStream json = new PathMatchingResourcePatternResolver()
                .getResource("classpath:" + MANIFEST)
                .getInputStream()) {
            Manifest manifest = JsonMapper.builder().build().readValue(json, Manifest.class);
            return new Corpus(
                    manifest.documents().stream().map(Entry::toDocument).toList());
        } catch (IOException e) {
            throw new UncheckedIOException("cannot read " + MANIFEST, e);
        }
    }

    /** Every file of the corpus folder but the manifest, by its path relative to the folder. */
    public static Map<String, byte[]> files() {
        PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
        try {
            String manifest =
                    resolver.getResource("classpath:" + MANIFEST).getURL().toString();
            String folder = manifest.substring(0, manifest.length() - "corpus.json".length());
            Map<String, byte[]> files = new TreeMap<>();
            for (Resource resource : resolver.getResources("classpath*:corpus/**")) {
                String url = resource.getURL().toString();
                // Folders come as resources too; only files that sit in this corpus folder count.
                if (resource.isReadable() && !url.endsWith("/") && url.startsWith(folder) && !url.equals(manifest)) {
                    try (InputStream content = resource.getInputStream()) {
                        files.put(url.substring(folder.length()), content.readAllBytes());
                    }
                }
            }
            return files;
        } catch (IOException e) {
            throw new UncheckedIOException("cannot read the corpus folder", e);
        }
    }

    record Manifest(List<Entry> documents) {}

    record Entry(
            String id,
            String title,
            String publisher,
            String version,
            String appliesFrom,
            String file,
            @Nullable String source,
            String checkedOn,
            String sha256) {

        CorpusDocument toDocument() {
            return new CorpusDocument(
                    id,
                    title,
                    publisher,
                    version,
                    LocalDate.parse(appliesFrom),
                    file,
                    source == null ? null : URI.create(source),
                    LocalDate.parse(checkedOn),
                    sha256);
        }
    }
}
