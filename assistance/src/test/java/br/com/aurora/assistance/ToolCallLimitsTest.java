package br.com.aurora.assistance;

import static br.com.aurora.assistance.adapters.springai.ScriptedChatModel.text;
import static br.com.aurora.assistance.adapters.springai.ScriptedChatModel.toolCall;
import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.assistance.adapters.springai.ScriptedChatModel;
import br.com.aurora.assistance.application.AnswerQuestion;
import br.com.aurora.assistance.domain.Answer;
import br.com.aurora.assistance.domain.ConversationId;
import br.com.aurora.assistance.domain.Question;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import reactor.core.publisher.Flux;

/**
 * A model that insists: it asks for aurora_policy_checkCoverage again and again, and never answers. RN14: a turn has a budget of tool
 * calls, and a turn past it goes to a person (lesson 08-07).
 */
@SpringBootTest
@Import(TestPolicyServer.class)
class ToolCallLimitsTest {

    static ScriptedChatModel model = insisting();

    static ScriptedChatModel insisting() {
        List<ScriptedChatModel.Reply> replies = new ArrayList<>();
        IntStream.range(0, 45)
                .forEach(i -> replies.add(toolCall(
                        "aurora_policy_checkCoverage",
                        "{\"policyNumber\": \"AUR-2026-000123\", \"coverage\": \"GLASS\"}")));
        replies.add(text("A sua apólice não cobre vidros."));
        return ScriptedChatModel.of(replies.toArray(ScriptedChatModel.Reply[]::new));
    }

    @TestConfiguration
    static class Scripted {

        @Bean
        @Primary
        ChatModel scriptedModel() {
            return new ChatModel() {
                @Override
                public ChatResponse call(Prompt prompt) {
                    return model.call(prompt);
                }

                @Override
                public Flux<ChatResponse> stream(Prompt prompt) {
                    return model.stream(prompt);
                }

                @Override
                public ChatOptions getOptions() {
                    return model.getOptions();
                }
            };
        }
    }

    @Autowired
    AnswerQuestion answerQuestion;

    @BeforeEach
    void anInsistingModel() {
        model = insisting();
    }

    @Test
    void aTurnPastTheBudgetOfToolCallsGoesToAPerson() {
        Answer answer = answerQuestion.answer(
                ConversationId.newOne(), new Question("A minha apólice AUR-2026-000123 cobre vidros?"));

        assertThat(answer).isEqualTo(Answer.HAND_OFF);
        assertThat(model.prompts()).hasSize(6);
    }

    @Test
    void theInsuredSeesNoPartOfTheBreachWhileTheAnswerStreams() {
        List<String> parts = new ArrayList<>();

        Answer answer = answerQuestion.answer(
                ConversationId.newOne(), new Question("A minha apólice AUR-2026-000123 cobre vidros?"), parts::add);

        assertThat(answer).isEqualTo(Answer.HAND_OFF);
        assertThat(parts).isEmpty();
        assertThat(model.prompts()).hasSize(6);
    }

    // The session keeps the results of the tools of a turn past the limit, and the next turn sends them to the model.
    @Test
    void theNextTurnReadsTheBreachAsAProblemOfTheAurora() {
        ConversationId conversation = ConversationId.newOne();
        answerQuestion.answer(conversation, new Question("A minha apólice AUR-2026-000123 cobre vidros?"));
        model = ScriptedChatModel.of(text("Pode me dizer o número da apólice?"));

        answerQuestion.answer(conversation, new Question("E roubo?"));

        Prompt next = model.prompts().getFirst();
        assertThat(next.getContents()).contains("A minha apólice AUR-2026-000123 cobre vidros?");
        assertThat(next.getInstructions().stream()
                        .filter(ToolResponseMessage.class::isInstance)
                        .map(ToolResponseMessage.class::cast)
                        .flatMap(message -> message.getResponses().stream())
                        .map(ToolResponseMessage.ToolResponse::responseData))
                .noneMatch(result -> result.contains("Tool call limit"))
                .anyMatch(result -> result.startsWith("{\"problem\":\"A pergunta anterior passou do limite"));
    }
}
