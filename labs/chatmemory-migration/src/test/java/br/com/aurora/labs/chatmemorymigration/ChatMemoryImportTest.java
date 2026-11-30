package br.com.aurora.labs.chatmemorymigration;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.labs.chatmemorymigration.ChatMemoryImport.Result;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.session.CreateSessionRequest;
import org.springframework.ai.session.SessionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/** The conversations kept by ChatMemory, copied to sessions: the session memory does not read their table. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:import-test")
class ChatMemoryImportTest {

    @Autowired
    ChatMemoryImport chatMemoryImport;

    @Autowired
    SessionService sessions;

    @Autowired
    JdbcTemplate jdbc;

    // The table of the old version, with the columns the import reads.
    @BeforeEach
    void oldTable() {
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS SPRING_AI_CHAT_MEMORY (
                    conversation_id VARCHAR(36) NOT NULL, content LONGVARCHAR NOT NULL, type VARCHAR(10) NOT NULL,
                    "timestamp" TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL, sequence_id BIGINT NOT NULL)""");
    }

    @Test
    void eachConversationBecomesASession() {
        String conversation = UUID.randomUUID().toString();
        keptByChatMemory(conversation, 1, "USER", "A placa é BRA2E19.");
        keptByChatMemory(conversation, 2, "ASSISTANT", "Anotei a placa BRA2E19.");

        assertThat(chatMemoryImport.run()).contains(new Result(conversation, 2, true));
        assertThat(sessions.getMessages(conversation))
                .extracting(message -> message.getMessageType() + ": " + message.getText())
                .containsExactly("USER: A placa é BRA2E19.", "ASSISTANT: Anotei a placa BRA2E19.");
    }

    // The new version answered in it before the import: its messages would land after the new ones.
    @Test
    void aConversationThatIsAlreadyASessionStaysOut() {
        String conversation = UUID.randomUUID().toString();
        keptByChatMemory(conversation, 1, "USER", "A placa é BRA2E19.");
        sessions.create(CreateSessionRequest.builder().id(conversation).build());
        sessions.appendMessage(conversation, new UserMessage("Qual é a placa?"));

        assertThat(chatMemoryImport.run()).contains(new Result(conversation, 1, false));
        assertThat(sessions.getMessages(conversation))
                .extracting(Message::getText)
                .containsExactly("Qual é a placa?");
    }

    private void keptByChatMemory(String conversation, int sequence, String type, String content) {
        jdbc.update(
                "INSERT INTO SPRING_AI_CHAT_MEMORY (conversation_id, content, type, sequence_id) VALUES (?, ?, ?, ?)",
                conversation,
                content,
                type,
                sequence);
    }
}
