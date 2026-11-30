package br.com.aurora.assistance;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.assistance.application.AnswerQuestion;
import br.com.aurora.assistance.domain.ConversationId;
import br.com.aurora.assistance.domain.Question;
import java.util.List;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.session.DefaultSessionService;
import org.springframework.ai.session.jdbc.JdbcSessionRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** The conversations in PostgreSQL: the log is rows of a table, and outlives the application (lesson 07-04). */
@SpringBootTest
@Testcontainers
class SessionRepositoryIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("pgvector/pgvector:0.8.7-pg18-trixie");

    @TestConfiguration
    static class FixedModel {

        @Bean
        @Primary
        ChatModel fixedModel() {
            return prompt -> new ChatResponse(List.of(new Generation(new AssistantMessage("Anotei a PLACA-1."))));
        }
    }

    @Autowired
    AnswerQuestion answerQuestion;

    @Autowired
    DataSource dataSource;

    @Test
    void eachMessageIsARowInTheDatabase() {
        ConversationId conversation = ConversationId.newOne();

        answerQuestion.answer(conversation, new Question("A placa é BRA2E19. Preciso de guincho."));

        assertThat(new JdbcTemplate(dataSource)
                        .queryForList(
                                "SELECT message_type FROM ai_session_event WHERE session_id = ? ORDER BY seq",
                                String.class,
                                conversation.value()))
                .containsExactly("USER", "ASSISTANT");
    }

    // Another SessionService on the same database, as the application after a restart, or a second instance.
    @Test
    void anotherInstanceReadsTheConversation() {
        ConversationId conversation = ConversationId.newOne();
        answerQuestion.answer(conversation, new Question("A placa é BRA2E19. Preciso de guincho."));

        var anotherInstance = DefaultSessionService.builder()
                .sessionRepository(
                        JdbcSessionRepository.builder().dataSource(dataSource).build())
                .build();

        assertThat(anotherInstance.getMessages(conversation.value()))
                .extracting(Message::getText)
                .containsExactly("A placa é BRA2E19. Preciso de guincho.", "Anotei a BRA2E19.");
    }
}
