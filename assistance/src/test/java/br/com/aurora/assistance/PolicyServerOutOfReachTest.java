package br.com.aurora.assistance;

import static br.com.aurora.assistance.adapters.springai.ScriptedChatModel.text;
import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.assistance.adapters.springai.ScriptedChatModel;
import br.com.aurora.assistance.application.AnswerQuestion;
import br.com.aurora.assistance.domain.Answer;
import br.com.aurora.assistance.domain.ConversationId;
import br.com.aurora.assistance.domain.Question;
import java.util.Objects;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * The policy server out of reach: the assistant starts, answers, and the model gets no tool of the policy. The client
 * leaves the tools of a connection out while its server cannot be reached, with a WARN in the log (lesson 12-02).
 */
@SpringBootTest(properties = "spring.ai.mcp.client.streamable-http.connections.aurora-policy.url=http://localhost:1")
class PolicyServerOutOfReachTest {

    static ScriptedChatModel model = ScriptedChatModel.of(text("Não consigo consultar a sua apólice agora."));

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
                public ChatOptions getOptions() {
                    return model.getOptions();
                }
            };
        }
    }

    @Autowired
    AnswerQuestion answerQuestion;

    @Test
    void theModelGetsNoToolOfThePolicy() {
        Answer answer = answerQuestion.answer(
                ConversationId.newOne(), new Question("A minha apólice AUR-2026-000123 cobre vidros?"));

        var options = (ToolCallingChatOptions)
                Objects.requireNonNull(model.prompts().getFirst().getOptions());
        assertThat(Objects.requireNonNull(options.getToolCallbacks()).stream()
                        .map(tool -> tool.getToolDefinition().name()))
                .containsExactlyInAnyOrder(
                        "conversation_search", "authorizeRepair", "consultDocuments", "requestShopEstimate");
        assertThat(answer.text()).isEqualTo("Não consigo consultar a sua apólice agora.");
    }
}
