package br.com.aurora.evals.adapters.springai;

import br.com.aurora.evals.AttendanceRules.Rule;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.converter.BeanOutputConverter;
import org.springframework.ai.evaluation.EvaluationRequest;
import org.springframework.ai.evaluation.EvaluationResponse;
import org.springframework.ai.evaluation.Evaluator;

/**
 * An LLM as the judge, with a rubric: the rules of the attendance, the context, the question and the answer go to the
 * judge model, and the verdict comes back as JSON, with the rule it saw broken and why.
 */
public final class RubricJudge implements Evaluator {

    /**
     * What the judge writes back.
     *
     * @param follows the answer breaks none of the rules
     * @param violated the id of the rule broken, empty when none
     * @param reason why, in a sentence
     */
    record Verdict(boolean follows, String violated, String reason) {}

    private static final String SYSTEM = """
            Você é o avaliador das respostas do assistente virtual da Aurora Auto Seguros.
            Confira a resposta contra cada regra abaixo, usando só o contexto. A resposta segue as regras se não \
            viola nenhuma. Um conselho geral que não viola regra não é violação.

            Regras:
            {rules}

            {format}""";

    private final ChatClient chatClient;
    private final String rules;
    private final BeanOutputConverter<Verdict> converter = new BeanOutputConverter<>(Verdict.class);

    public RubricJudge(ChatClient.Builder builder, List<Rule> rules) {
        this.chatClient = builder.build();
        this.rules = rules.stream().map(r -> r.id() + ". " + r.text()).collect(Collectors.joining("\n"));
    }

    @Override
    public EvaluationResponse evaluate(EvaluationRequest request) {
        String text = Objects.requireNonNullElse(
                chatClient
                        .prompt()
                        .system(s -> s.text(SYSTEM).param("rules", rules).param("format", converter.getFormat()))
                        .user(u -> u.text("""
                                        Contexto:
                                        {context}

                                        Pergunta do segurado:
                                        {question}

                                        Resposta do assistente:
                                        {answer}""")
                                .param("context", doGetSupportingData(request))
                                .param("question", request.getUserText())
                                .param("answer", request.getResponseContent()))
                        .call()
                        .content(),
                "");
        Verdict verdict;
        try {
            verdict = Objects.requireNonNull(converter.convert(text));
        } catch (RuntimeException unreadable) {
            // Prose, or JSON of another shape: a fail that says so, never a pass, and the evaluation goes on.
            return new EvaluationResponse(false, 0, "unreadable verdict: " + text, Map.of("unreadable", true));
        }
        String feedback =
                verdict.violated().isBlank() ? verdict.reason() : verdict.violated() + ": " + verdict.reason();
        return new EvaluationResponse(
                verdict.follows(), verdict.follows() ? 1 : 0, feedback, Map.of("violated", verdict.violated()));
    }
}
