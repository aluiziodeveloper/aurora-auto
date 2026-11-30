package br.com.aurora.assistance;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.assistance.application.AnswerQuestion;
import br.com.aurora.assistance.domain.ConversationId;
import br.com.aurora.assistance.domain.Question;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/** RN04 in the summary of a conversation: the summarizer calls the model with no ChatClient (lesson 07-03). */
@SpringBootTest(
        properties = {
            "aurora.assistance.conversation.max-turns=1",
            "aurora.assistance.conversation.keep-turns=1",
            "aurora.assistance.conversation.summarize=true"
        })
class MaskedSummaryTest {

    static final List<Prompt> PROMPTS = new ArrayList<>();

    @TestConfiguration
    static class RecordingModel {

        @Bean
        @Primary
        ChatModel recordingModel() {
            return prompt -> {
                PROMPTS.add(prompt);
                return new ChatResponse(List.of(new Generation(new AssistantMessage("Anotei a PLACA-1."))));
            };
        }
    }

    @Autowired
    AnswerQuestion answerQuestion;

    @Test
    void theSummaryIsWrittenWithThePlateMasked() {
        ConversationId conversation = ConversationId.newOne();

        answerQuestion.answer(conversation, new Question("A placa é BRA2E19. Preciso de guincho."));
        answerQuestion.answer(conversation, new Question("O guincho já foi acionado?"));

        // Two turns went past one: the first one was summarized.
        assertThat(PROMPTS).hasSize(3);
        assertThat(PROMPTS)
                .flatExtracting(Prompt::getInstructions)
                .extracting(Message::getText)
                .noneMatch(text -> text.contains("BRA2E19"));
    }
}
