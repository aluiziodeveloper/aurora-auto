package br.com.aurora.knowledge.adapters.springai;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.knowledge.adapters.classpath.ClasspathCorpus;
import br.com.aurora.knowledge.domain.PassageRef;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The questions of the recall measure against the corpus that goes in the jar, in every build. */
class RetrievalQuestionsTest {

    @Test
    void everyExpectedPassageIsInTheCorpus() {
        // A section renamed or a document replaced would turn the expected passage into one nobody can find, and the
        // recall would drop for a reason that is not the search.
        List<PassageRef> corpus = CorpusDocuments.of(ClasspathCorpus.manifest(), ClasspathCorpus.files()).stream()
                .map(document -> new PassageRef(
                        String.valueOf(document.getMetadata().get("document_id")),
                        String.valueOf(document.getMetadata().get("section"))))
                .toList();

        assertThat(RetrievalQuestions.read().questions())
                .isNotEmpty()
                .allSatisfy(
                        question -> assertThat(corpus).as(question.question()).containsAll(question.expected()));
    }

    @Test
    void everyQuestionIsAskedOnce() {
        assertThat(RetrievalQuestions.read().questions().stream().map(RetrievalQuestions.Question::question))
                .doesNotHaveDuplicates();
    }
}
