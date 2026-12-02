package br.com.aurora.knowledge.adapters.classpath;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.knowledge.domain.Corpus;
import br.com.aurora.knowledge.domain.CorpusDocument;
import java.net.URI;
import java.util.Objects;
import org.junit.jupiter.api.Test;

/** The corpus that goes in the jar: the build fails if a file and the manifest disagree. */
class ShippedCorpusTest {

    @Test
    void theCorpusFolderIsExactlyWhatTheManifestDeclares() {
        Corpus corpus = ClasspathCorpus.manifest();

        assertThat(corpus.problems(ClasspathCorpus.files())).isEmpty();
    }

    @Test
    void theRegulationsComeFromTheSusepSite() {
        assertThat(ClasspathCorpus.manifest().documents())
                .filteredOn(document -> !document.publisher().equals("Aurora Auto"))
                .isNotEmpty()
                .allSatisfy(document -> assertThat(source(document).getHost()).isEqualTo("www2.susep.gov.br"));
    }

    private static URI source(CorpusDocument document) {
        return Objects.requireNonNull(document.source(), document.id());
    }
}
