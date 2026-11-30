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
import org.springframework.ai.session.EventType;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.session.SessionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/** The rule of the active view, as the application wires it: past max-turns, only the last keep-turns stay. */
@SpringBootTest(
        properties = {
            "aurora.assistance.conversation.max-turns=3",
            "aurora.assistance.conversation.keep-turns=2",
            "aurora.assistance.conversation.summarize=false"
        })
class ConversationWindowTest {

    static final List<Prompt> PROMPTS = new ArrayList<>();

    @TestConfiguration
    static class RecordingModel {

        @Bean
        @Primary
        ChatModel recordingModel() {
            return prompt -> {
                PROMPTS.add(prompt);
                return new ChatResponse(List.of(new Generation(new AssistantMessage("Resposta " + PROMPTS.size()))));
            };
        }
    }

    @Autowired
    AnswerQuestion answerQuestion;

    @Autowired
    SessionService sessions;

    @Test
    void pastTheLimitTheModelSeesOnlyTheLastTurns() {
        ConversationId conversation = ConversationId.newOne();

        for (int turn = 1; turn <= 5; turn++) {
            answerQuestion.answer(conversation, new Question("Pergunta " + turn));
        }

        // Four turns went past three: the view kept the third and the fourth.
        assertThat(PROMPTS.getLast().getInstructions())
                .extracting(Message::getText)
                .containsExactly(
                        PROMPTS.getLast().getSystemMessage().getText(),
                        "Pergunta 3",
                        "Resposta 3",
                        "Pergunta 4",
                        "Resposta 4",
                        "Pergunta 5");
    }

    @Test
    void theLogKeepsEveryEvent() {
        ConversationId conversation = ConversationId.newOne();

        for (int turn = 1; turn <= 5; turn++) {
            answerQuestion.answer(conversation, new Question("Pergunta " + turn));
        }

        List<SessionEvent> events = sessions.getEvents(conversation.value());
        assertThat(events)
                .filteredOn(event -> event.getType().equals(EventType.MESSAGE))
                .hasSize(10);
        assertThat(events)
                .filteredOn(event -> event.getType().equals(EventType.COMPACTION))
                .hasSize(1);
    }
}
