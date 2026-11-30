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

/** RN04 in the application context: every ChatClient the assistant builds masks before the model. */
@SpringBootTest
class MaskingWiringTest {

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

    // The session keeps the answer as the policyholder read it, with the plate back in it. The next call sends that
    // answer to the model (lesson 07-02).
    @Test
    void theAnswersOfTheConversationReachTheModelMaskedToo() {
        ConversationId conversation = ConversationId.newOne();

        answerQuestion.answer(conversation, new Question("A placa é BRA2E19. Preciso de guincho."));
        answerQuestion.answer(conversation, new Question("Qual placa você anotou?"));

        assertThat(PROMPTS.getLast().getInstructions())
                .extracting(Message::getText)
                .noneMatch(text -> text.contains("BRA2E19"));
    }

    @Test
    void theAssistantMasksWhatThePolicyholderWrites() {
        answerQuestion.answer(
                ConversationId.newOne(), new Question("Meu telefone é (11) 98765-4321. A franquia cobre vidros?"));

        assertThat(PROMPTS.getLast().getUserMessage().getText())
                .isEqualTo("Meu telefone é [telefone]. A franquia cobre vidros?");
    }
}
