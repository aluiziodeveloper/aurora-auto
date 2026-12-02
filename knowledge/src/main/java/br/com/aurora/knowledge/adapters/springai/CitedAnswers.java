package br.com.aurora.knowledge.adapters.springai;

import br.com.aurora.knowledge.domain.Answer;
import br.com.aurora.knowledge.domain.Citation;
import br.com.aurora.shared.domain.PersonalDataMask;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.core.io.Resource;

/** A question answered by a model from the passages found for it, each claim citing the passage it comes from. */
public final class CitedAnswers {

    private final ChatClient chatClient;
    private final Resource systemPrompt;

    public CitedAnswers(ChatClient.Builder builder, Resource systemPrompt) {
        this.chatClient = builder.build();
        this.systemPrompt = systemPrompt;
    }

    /**
     * @param passages what the search found for the question, among the ones the reader may read (RN03)
     */
    public Answer answer(String question, List<Document> passages) {
        List<Citation> sources = passages.stream().map(CitedAnswers::citationOf).toList();
        if (sources.isEmpty()) {
            // Asked with nothing to cite, the model would answer from what it learned: no source, no answer.
            return Answer.of("", sources);
        }
        String reply = chatClient
                .prompt()
                .system(systemPrompt)
                // RN04: the passages come redacted from the index, the question comes as the policyholder wrote it.
                .user(PersonalDataMask.redact(userText(question, passages, sources)))
                .call()
                .content();
        return Answer.of(Objects.requireNonNullElse(reply, ""), sources);
    }

    // Each passage goes with the number the answer cites it by, where it comes from, and from when it applies.
    private static String userText(String question, List<Document> passages, List<Citation> sources) {
        StringBuilder text = new StringBuilder("Trechos:\n");
        for (int i = 0; i < passages.size(); i++) {
            text.append("\n[")
                    .append(i + 1)
                    .append("] ")
                    .append(sources.get(i).label())
                    .append('\n')
                    .append(passages.get(i).getText())
                    .append('\n');
        }
        return text.append("\nPergunta: ").append(question).toString();
    }

    static Citation citationOf(Document passage) {
        Map<String, Object> metadata = passage.getMetadata();
        @Nullable Object page = metadata.get("page");
        @Nullable Object source = metadata.get("source");
        return new Citation(
                required(metadata, "title"),
                required(metadata, "version"),
                required(metadata, "section"),
                page instanceof Number number ? number.intValue() : null,
                source == null ? null : URI.create(source.toString()),
                LocalDate.parse(required(metadata, CorpusDocuments.APPLIES_FROM)));
    }

    private static String required(Map<String, Object> metadata, String key) {
        return Objects.requireNonNull(metadata.get(key), () -> "a passage of the corpus has " + key)
                .toString();
    }
}
