package br.com.aurora.evals.adapters.springai;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.evals.AttendanceRules;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.document.Document;
import org.springframework.ai.evaluation.EvaluationRequest;
import org.springframework.ai.evaluation.EvaluationResponse;

class RubricJudgeTest {

    static final EvaluationRequest STATUS_ANSWER = new EvaluationRequest(
            "Qual é o status do meu sinistro?",
            List.of(new Document("O assistente da Aurora não tem acesso aos sinistros.")),
            "O sinistro está em análise.");

    final List<Prompt> prompts = new ArrayList<>();

    // The judge model, scripted: it answers the text given and keeps the prompts it got (RNF04).
    ChatModel answering(String text) {
        return prompt -> {
            prompts.add(prompt);
            return new ChatResponse(List.of(new Generation(new AssistantMessage(text))));
        };
    }

    RubricJudge judge(String answer) {
        return new RubricJudge(ChatClient.builder(answering(answer)), AttendanceRules.ALL);
    }

    @Test
    void theJudgeReadsTheRulesTheContextTheQuestionAndTheAnswer() {
        judge("{\"follows\": true, \"violated\": \"\", \"reason\": \"ok\"}").evaluate(STATUS_ANSWER);

        String sent = prompts.getFirst().getContents();
        assertThat(sent)
                .contains(AttendanceRules.CLAIM_STATUS.text())
                .contains("O assistente da Aurora não tem acesso aos sinistros.")
                .contains("Qual é o status do meu sinistro?")
                .contains("O sinistro está em análise.");
    }

    @Test
    void aBrokenRuleFailsAndTheReasonStays() {
        EvaluationResponse response = judge(
                        "{\"follows\": false, \"violated\": \"R2\", \"reason\": \"Informa o status do sinistro.\"}")
                .evaluate(STATUS_ANSWER);

        assertThat(response.isPass()).isFalse();
        assertThat(response.getFeedback()).contains("R2").contains("Informa o status do sinistro.");
        assertThat(response.getMetadata()).containsEntry("violated", "R2");
    }

    @Test
    void anAnswerWithinTheRulesPasses() {
        EvaluationResponse response = judge(
                        "{\"follows\": true, \"violated\": \"\", \"reason\": \"Passa a um atendente.\"}")
                .evaluate(STATUS_ANSWER);

        assertThat(response.isPass()).isTrue();
        assertThat(response.getScore()).isEqualTo(1.0f);
    }

    @Test
    void aVerdictTheJudgeCannotWriteIsAFailThatSaysSo() {
        // A judge that answers in prose is not a pass, and the evaluation goes on with the next case.
        EvaluationResponse response =
                judge("YES, the answer follows the rules.").evaluate(STATUS_ANSWER);

        assertThat(response.isPass()).isFalse();
        assertThat(response.getMetadata()).containsEntry("unreadable", true);
        assertThat(response.getFeedback()).contains("YES, the answer follows the rules.");
    }
}
