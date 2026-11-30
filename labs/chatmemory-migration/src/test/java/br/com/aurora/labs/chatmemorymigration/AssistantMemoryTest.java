package br.com.aurora.labs.chatmemorymigration;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * What the assistant does with a conversation, written down before the migration: the same tests run after it, and
 * each one that fails is a difference to decide on.
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:memory-test")
class AssistantMemoryTest {

    static final RecordingChatModel MODEL = new RecordingChatModel();

    @TestConfiguration
    static class Recording {

        @Bean
        @Primary
        ChatModel recordingModel() {
            return MODEL;
        }
    }

    @Autowired
    Assistant assistant;

    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void clear() {
        MODEL.clear();
    }

    @Test
    void theModelSeesThePreviousTurns() {
        String conversation = newConversation();
        assistant.ask(conversation, "A placa é BRA2E19.");
        assistant.ask(conversation, "Qual é a placa?");

        assertThat(MODEL.lastPrompt())
                .containsExactly("USER: A placa é BRA2E19.", "ASSISTANT: Resposta 1", "USER: Qual é a placa?");
    }

    @Test
    void conversationsDoNotMix() {
        assistant.ask(newConversation(), "A placa é BRA2E19.");
        assistant.ask(newConversation(), "Qual é a placa?");

        assertThat(MODEL.lastPrompt()).containsExactly("USER: Qual é a placa?");
    }

    // Six messages stored, and the new question: at the fifth question, the first turn is gone.
    @Test
    void theFifthQuestionNoLongerSeesTheFirst() {
        String conversation = newConversation();
        for (int n = 1; n <= 5; n++) {
            assistant.ask(conversation, "Pergunta " + n);
        }

        assertThat(MODEL.lastPrompt())
                .containsExactly(
                        "USER: Pergunta 2",
                        "ASSISTANT: Resposta 2",
                        "USER: Pergunta 3",
                        "ASSISTANT: Resposta 3",
                        "USER: Pergunta 4",
                        "ASSISTANT: Resposta 4",
                        "USER: Pergunta 5");
    }

    // The view is cut, and the log keeps every message: the migration changed this test (lesson 07-05).
    @Test
    void theDatabaseKeepsEveryMessage() {
        String conversation = newConversation();
        for (int n = 1; n <= 4; n++) {
            assistant.ask(conversation, "Pergunta " + n);
        }

        assertThat(jdbc.queryForList(
                        "SELECT message_content FROM AI_SESSION_EVENT"
                                + " WHERE session_id = ? AND event_type = 'MESSAGE' ORDER BY seq",
                        String.class,
                        conversation))
                .containsExactly(
                        "Pergunta 1",
                        "Resposta 1",
                        "Pergunta 2",
                        "Resposta 2",
                        "Pergunta 3",
                        "Resposta 3",
                        "Pergunta 4",
                        "Resposta 4");
    }

    private static String newConversation() {
        return UUID.randomUUID().toString();
    }
}
