package br.com.aurora.assistance;

import static br.com.aurora.assistance.adapters.springai.ScriptedChatModel.text;
import static br.com.aurora.assistance.adapters.springai.ScriptedChatModel.toolCall;
import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.assistance.adapters.springai.ScriptedChatModel;
import br.com.aurora.assistance.application.ReportClaimByConversation;
import br.com.aurora.assistance.domain.Answer;
import br.com.aurora.assistance.domain.ConversationId;
import br.com.aurora.assistance.domain.NoticeOutcome;
import br.com.aurora.assistance.domain.Question;
import java.time.LocalDate;
import java.time.ZoneId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * The notice agent (lesson 12-06): the conversation is the model's, the notice is one tool, and what comes after it is
 * the use case of the claims context (D80). No policy server here: the notice agent does not need its tools.
 */
@SpringBootTest
class NoticeAgentTest {

    static ScriptedChatModel model = ScriptedChatModel.of(text("Qual é a placa do carro?"));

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

        // The claims API of the back office, in memory: the agent reaches it through this port.
        @Bean
        @Primary
        InMemoryClaimNotices inMemoryClaimNotices() {
            return new InMemoryClaimNotices();
        }
    }

    @Autowired
    ReportClaimByConversation noticeAgent;

    @Autowired
    InMemoryClaimNotices notices;

    @BeforeEach
    void aScriptThatOnlyAsks() {
        model = ScriptedChatModel.of(text("Qual é a placa do carro?"));
        notices.sent.clear();
        notices.outcome = null;
    }

    @Test
    void theNoticeAgentGetsOnlyTheToolsOfTheNoticeAndOfTheInspection() {
        Answer answer = noticeAgent.answer(ConversationId.newOne(), new Question("Bateram no meu carro ontem."));

        assertThat(answer.text()).isEqualTo("Qual é a placa do carro?");
        assertThat(PartnerToolsTest.toolNames(model.prompts().getFirst()))
                .containsExactlyInAnyOrder("reportClaim", "scheduleInspection", "handOffToAssistant");
    }

    // RN10: the key of the notice is the conversation's, so a repeated call gets the same claim. RN04: the model wrote
    // the pseudonym it read; the claims API gets the plate the policyholder wrote.
    @Test
    void theNoticeGoesToTheClaimsApiWithTheKeyOfTheConversationAndThePlateWritten() {
        ConversationId conversation = ConversationId.newOne();
        model = ScriptedChatModel.of(
                toolCall(
                        "reportClaim",
                        "{\"policyNumber\": \"AUR-2026-000123\", \"plate\": \"PLACA-1\", \"eventDate\":"
                                + " \"03/12/2026\", \"vehicle\": \"NEEDS_TOW\"}"),
                text("Aviso registrado."));

        noticeAgent.answer(
                conversation,
                new Question("Bateram no meu carro ontem, 03/12/2026. Apólice AUR-2026-000123, placa BRA2E19. Ele"
                        + " não anda."));

        assertThat(notices.sent)
                .containsExactly(new InMemoryClaimNotices.Sent(
                        "notice-" + conversation.value(),
                        "AUR-2026-000123",
                        "BRA2E19",
                        LocalDate.of(2026, 12, 3),
                        true));
        assertThat(PartnerToolsTest.toolResults(model.prompts().get(1)))
                .containsExactly(
                        "{\"answer\":{\"claim\":\"7c1e4b2a-9d3f-4e8a-b5c6-1f2a3b4c5d6e\",\"towRequested\":true}}");
    }

    // The model copies the word the policyholder said, and the code counts the date from today in Brasília: qwen3:8b
    // asked the date again rather than count it (lesson 12-06).
    @Test
    void ontemIsTheDayBeforeTodayInBrasilia() {
        model = ScriptedChatModel.of(
                toolCall(
                        "reportClaim",
                        "{\"policyNumber\": \"AUR-2026-000123\", \"plate\": \"BRA2E19\", \"eventDate\": \"ontem\","
                                + " \"vehicle\": \"DRIVABLE\"}"),
                text("Aviso registrado."));

        noticeAgent.answer(
                ConversationId.newOne(), new Question("Bateram no meu carro ontem. Apólice AUR-2026-000123."));

        assertThat(notices.sent.getFirst().eventDate())
                .isEqualTo(LocalDate.now(ZoneId.of("America/Sao_Paulo")).minusDays(1));
    }

    // The model said "Aviso de sinistro registrado" with no call to reportClaim (lesson 12-06): the receipt of the
    // notice is the code's, from the answer of the claims context, and the model never writes it.
    @Test
    void theReceiptOfTheNoticeComesFromTheCodeAndOnlyAfterTheClaimsContextAnswered() {
        ConversationId conversation = ConversationId.newOne();
        model = ScriptedChatModel.of(text("Aviso de sinistro registrado."));
        Answer withNoCall = noticeAgent.answer(conversation, new Question("Bateram no meu carro hoje."));

        model = ScriptedChatModel.of(
                toolCall(
                        "reportClaim",
                        "{\"policyNumber\": \"AUR-2026-000123\", \"plate\": \"BRA2E19\", \"eventDate\": \"hoje\","
                                + " \"vehicle\": \"NEEDS_TOW\"}"),
                text("Obrigado pelas informações."));
        Answer afterTheCall = noticeAgent.answer(conversation, new Question("Apólice AUR-2026-000123, placa BRA2E19."));

        assertThat(withNoCall.text()).doesNotContain("Número do sinistro");
        assertThat(afterTheCall.text())
                .isEqualTo("Obrigado pelas informações.\n\nAviso registrado. Número do sinistro:"
                        + " 7c1e4b2a-9d3f-4e8a-b5c6-1f2a3b4c5d6e. A Aurora pediu o guincho.");
    }

    // RN01: the claims context refuses a notice the policy does not cover; the model reads why, and what to do.
    @Test
    void aRefusedNoticeReachesTheModelAsAProblem() {
        model = ScriptedChatModel.of(
                toolCall(
                        "reportClaim",
                        "{\"policyNumber\": \"AUR-2026-000999\", \"plate\": \"BRA2E19\", \"eventDate\":"
                                + " \"03/12/2026\", \"vehicle\": \"DRIVABLE\"}"),
                text("Não consegui registrar."));
        notices.outcome = new NoticeOutcome.Refused(NoticeOutcome.Reason.POLICY_NOT_FOUND);

        noticeAgent.answer(ConversationId.newOne(), new Question("Apólice AUR-2026-000999, placa BRA2E19, ontem."));

        assertThat(PartnerToolsTest.toolResults(model.prompts().get(1)))
                .containsExactly("{\"problem\":\"A Aurora não tem apólice com esse número.\","
                        + "\"instruction\":\"Peça ao segurado para conferir o número da apólice. Não invente outro"
                        + " número.\"}");
    }
}
