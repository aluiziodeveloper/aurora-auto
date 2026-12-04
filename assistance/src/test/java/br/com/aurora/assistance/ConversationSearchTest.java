package br.com.aurora.assistance;

import static br.com.aurora.assistance.adapters.springai.ScriptedChatModel.text;
import static br.com.aurora.assistance.adapters.springai.ScriptedChatModel.toolCall;
import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.assistance.adapters.springai.ScriptedChatModel;
import br.com.aurora.assistance.application.AnswerQuestion;
import br.com.aurora.assistance.domain.Answer;
import br.com.aurora.assistance.domain.ConversationId;
import br.com.aurora.assistance.domain.Question;
import java.util.List;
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

/**
 * The model searches the whole log of the conversation, also what the compaction took out of the view. One turn kept
 * of one: by the second question, the first one is out of the view (lesson 07-04).
 */
@SpringBootTest(
        properties = {
            "aurora.assistance.conversation.max-turns=1",
            "aurora.assistance.conversation.keep-turns=1",
            "aurora.assistance.conversation.summarize=false"
        })
// The assistant does not answer without the tools of the policy (lesson 12-04).
@Import(TestPolicyServer.class)
class ConversationSearchTest {

    // A new script for each test: the bean hands each call to it.
    static ScriptedChatModel model = script();

    static ScriptedChatModel script() {
        return ScriptedChatModel.of(
                text("Anotei a PLACA-1."),
                text("O guincho está a caminho."),
                toolCall("conversation_search", "{\"query\": \"placa\"}"),
                text("Você informou a PLACA-1."));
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
                public ChatOptions getOptions() {
                    return model.getOptions();
                }
            };
        }
    }

    @Autowired
    AnswerQuestion answerQuestion;

    @BeforeEach
    void newScript() {
        model = script();
    }

    @Test
    void theModelFindsWhatLeftTheView() {
        Answer answer = askThePlateAfterTheView();

        // The fourth call to the model carries the result of the search; the answer comes back with the plate.
        assertThat(searchResults()).singleElement().asString().contains("A placa é");
        assertThat(answer.text()).isEqualTo("Você informou a BRA2E19.");
    }

    @Test
    void theResultsOfTheSearchReachTheModelMasked() {
        askThePlateAfterTheView();

        assertThat(searchResults()).singleElement().asString().doesNotContain("BRA2E19");
    }

    private Answer askThePlateAfterTheView() {
        ConversationId conversation = ConversationId.newOne();
        answerQuestion.answer(conversation, new Question("A placa é BRA2E19. Preciso de guincho."));
        answerQuestion.answer(conversation, new Question("O guincho já foi acionado?"));
        return answerQuestion.answer(conversation, new Question("Qual placa eu informei?"));
    }

    private static List<String> searchResults() {
        // Two turns, then the third: the call that asks for the search, and the call with its result.
        assertThat(model.prompts()).hasSize(4);
        return model.prompts().get(3).getInstructions().stream()
                .filter(ToolResponseMessage.class::isInstance)
                .map(ToolResponseMessage.class::cast)
                .flatMap(message -> message.getResponses().stream())
                .map(ToolResponseMessage.ToolResponse::responseData)
                .toList();
    }
}
