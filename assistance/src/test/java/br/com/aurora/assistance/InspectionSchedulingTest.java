package br.com.aurora.assistance;

import static br.com.aurora.assistance.adapters.springai.ScriptedChatModel.text;
import static br.com.aurora.assistance.adapters.springai.ScriptedChatModel.toolCall;
import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.assistance.adapters.springai.ScriptedChatModel;
import br.com.aurora.assistance.adapters.springai.SessionConversationClaims;
import br.com.aurora.assistance.application.ConversationClaims;
import br.com.aurora.assistance.application.ReportClaimByConversation;
import br.com.aurora.assistance.domain.Answer;
import br.com.aurora.assistance.domain.ConversationId;
import br.com.aurora.assistance.domain.Question;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.session.DefaultSessionService;
import org.springframework.ai.session.jdbc.JdbcSessionRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * RF03: after the notice, the inspection of the claim, in the same conversation (lesson 12-07; D82). The model never
 * writes the number of the claim: the code takes the claim this conversation reported.
 */
@SpringBootTest
class InspectionSchedulingTest {

    static final String NOTICE = "{\"policyNumber\": \"AUR-2026-000123\", \"plate\": \"BRA2E19\", \"eventDate\":"
            + " \"ontem\", \"vehicle\": \"DRIVABLE\"}";
    static final UUID CLAIM = UUID.fromString("7c1e4b2a-9d3f-4e8a-b5c6-1f2a3b4c5d6e");

    static ScriptedChatModel model = ScriptedChatModel.of(text("Quer agendar a vistoria?"));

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

        // The claims API of the back office, in memory: the notices and the inspections.
        @Bean
        @Primary
        InMemoryClaimNotices inMemoryClaimNotices() {
            return new InMemoryClaimNotices();
        }

        @Bean
        @Primary
        InMemoryClaimInspections inMemoryClaimInspections() {
            return new InMemoryClaimInspections();
        }
    }

    @Autowired
    ReportClaimByConversation noticeAgent;

    @Autowired
    InMemoryClaimInspections inspections;

    @BeforeEach
    void noInspectionYet() {
        inspections.started.clear();
    }

    @Test
    void afterTheNoticeTheInspectionOfTheClaimOfTheConversationIsScheduled() {
        ConversationId conversation = ConversationId.newOne();
        model = ScriptedChatModel.of(
                toolCall("reportClaim", NOTICE),
                text("Quer agendar a vistoria?"),
                toolCall("scheduleInspection", "{}"),
                text("Pronto."));

        noticeAgent.answer(conversation, new Question("Bateram no meu carro ontem. Apólice AUR-2026-000123, BRA2E19."));
        Answer answer = noticeAgent.answer(conversation, new Question("Sim, pode agendar a vistoria."));

        assertThat(inspections.started).containsExactly(CLAIM);
        assertThat(answer.text()).isEqualTo("Pronto.\n\nVistoria pedida para o sinistro " + CLAIM + ".");
    }

    @Test
    void withNoNoticeInTheConversationNothingIsScheduled() {
        model = ScriptedChatModel.of(toolCall("scheduleInspection", "{}"), text("Primeiro, o aviso."));

        Answer answer = noticeAgent.answer(ConversationId.newOne(), new Question("Quero agendar a vistoria."));

        assertThat(inspections.started).isEmpty();
        assertThat(answer.text()).isEqualTo("Primeiro, o aviso.");
        assertThat(PartnerToolsTest.toolResults(model.prompts().get(1)))
                .containsExactly("{\"problem\":\"Esta conversa ainda não registrou um aviso de sinistro.\","
                        + "\"instruction\":\"Registre o aviso antes: pergunte ao segurado o que falta.\"}");
    }

    @Autowired
    ConversationClaims claims;

    @Autowired
    DataSource dataSource;

    // RF03: a conversation lasts weeks. The claim of the conversation is an event of its session, in the database: the
    // application after a restart, or a second instance, finds it.
    @Test
    void theClaimOfTheConversationOutlivesTheApplication() {
        ConversationId conversation = ConversationId.newOne();
        claims.reported(conversation, CLAIM);

        var anotherInstance = new SessionConversationClaims(DefaultSessionService.builder()
                .sessionRepository(
                        JdbcSessionRepository.builder().dataSource(dataSource).build())
                .build());

        assertThat(anotherInstance.of(conversation)).contains(CLAIM);
    }
}
