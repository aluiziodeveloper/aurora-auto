package br.com.aurora.knowledge.adapters.springai;

import br.com.aurora.knowledge.domain.PassageRef;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import tools.jackson.databind.json.JsonMapper;

/**
 * The questions of policyholders with the passages each one needs, written by reading the corpus: what the search
 * should find (lesson 09-10). In {@code src/test/resources/retrieval/questions.json}.
 */
record RetrievalQuestions(List<Question> questions) {

    record Question(String question, Set<PassageRef> expected) {}

    // As in the file: each expected passage is [document id, section].
    private record Entry(String question, List<List<String>> expected) {}

    static RetrievalQuestions read() {
        try (InputStream json = Objects.requireNonNull(
                RetrievalQuestions.class.getResourceAsStream("/retrieval/questions.json"),
                "retrieval/questions.json")) {
            List<Question> questions =
                    JsonMapper.builder().build().readerForListOf(Entry.class).<List<Entry>>readValue(json).stream()
                            .map(entry -> new Question(
                                    entry.question(),
                                    new LinkedHashSet<>(entry.expected().stream()
                                            .map(ref -> new PassageRef(ref.get(0), ref.get(1)))
                                            .toList())))
                            .toList();
            return new RetrievalQuestions(questions);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
