package br.com.aurora.assistance;

import br.com.aurora.assistance.application.AnswerQuestion;
import br.com.aurora.assistance.application.RepairEstimates;
import br.com.aurora.assistance.domain.Answer;
import br.com.aurora.assistance.domain.ConversationId;
import br.com.aurora.assistance.domain.Question;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/**
 * Not part of the build: the decision of an adjuster across restarts (lesson 15-09). The conversation lives in the
 * Postgres of the compose, and the estimate in the back office, reached over HTTP at aurora.assistance.claims-api-url.
 * The first JVM asks to authorize an estimate above the limit; between the two, the back office restarts and the
 * adjuster authorizes; the second JVM asks again. Run with -Dtest=AdjusterDecisionCheck#asks -Destimate=<id>, then
 * -Dtest=AdjusterDecisionCheck#asksAgain with the same -Destimate and -Dconversation=<id>.
 */
@SpringBootTest(
        properties = {
            "spring.datasource.url=jdbc:postgresql://postgres:5432/aurora",
            "spring.datasource.username=aurora",
            "spring.datasource.password=aurora"
        })
// The assistant does not answer without the tools of the policy (lesson 12-04).
@Import(TestPolicyServer.class)
class AdjusterDecisionCheck {

    @Autowired
    AnswerQuestion answerQuestion;

    @Autowired
    RepairEstimates estimates;

    @Value("${estimate:}")
    String estimate;

    @Value("${conversation:}")
    String conversation;

    @Test
    void asks() {
        ConversationId id = ConversationId.newOne();
        System.out.println("== JVM 1, pid " + ProcessHandle.current().pid() + ", conversation " + id.value());
        ask(id, "A oficina mandou o orçamento " + estimate + ", de R$ 7.800,00. Pode autorizar o reparo?");
    }

    @Test
    void asksAgain() {
        System.out.println("== JVM 2, pid " + ProcessHandle.current().pid() + ", conversation " + conversation);
        ask(new ConversationId(conversation), "E o orçamento " + estimate + "? O reparo já está autorizado?");
    }

    private void ask(ConversationId id, String question) {
        long start = System.nanoTime();
        Answer answer = answerQuestion.answer(id, new Question(question));
        System.out.printf(
                "  > %s%n  < %s%n  (%s, %d ms)%n  estimate in the back office: %s%n",
                question,
                answer.text().strip().replaceAll("\\s+", " "),
                answer.handedOff() ? "para uma pessoa" : "do modelo",
                (System.nanoTime() - start) / 1_000_000,
                estimates.find(UUID.fromString(estimate)).orElseThrow().status());
    }
}
