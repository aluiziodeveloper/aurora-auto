package br.com.aurora.assistance;

import static br.com.aurora.assistance.adapters.springai.ScriptedChatModel.text;
import static br.com.aurora.assistance.adapters.springai.ScriptedChatModel.toolCall;
import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.assistance.adapters.springai.ScriptedChatModel;
import br.com.aurora.assistance.application.ReportClaimByConversation;
import br.com.aurora.assistance.domain.Answer;
import br.com.aurora.assistance.domain.ConversationId;
import br.com.aurora.assistance.domain.Question;
import java.util.UUID;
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
 * The notice agent with a model that errs (lesson 12-08). Each script is something a model can do; the test says what
 * the code guarantees, whatever the model does.
 */
@SpringBootTest
class NoticeAgentScriptsTest {

    static final String NOTICE = "{\"policyNumber\": \"AUR-2026-000123\", \"plate\": \"BRA2E19\", \"eventDate\":"
            + " \"ontem\", \"vehicle\": \"DRIVABLE\"}";
    static final UUID CLAIM = UUID.fromString("7c1e4b2a-9d3f-4e8a-b5c6-1f2a3b4c5d6e");
    static final String RECEIPT = "Aviso registrado. Número do sinistro: " + CLAIM + ".";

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
    InMemoryClaimNotices notices;

    @Autowired
    InMemoryClaimInspections inspections;

    @BeforeEach
    void nothingSent() {
        notices.sent.clear();
        notices.outcome = null;
        inspections.started.clear();
    }

    // The model calls reportClaim twice in the same turn. RN10 gives the same claim to the same key: one claim, and the
    // policyholder reads its receipt once.
    @Test
    void theNoticeCalledTwiceInATurnIsOneClaimWithOneReceipt() {
        model = ScriptedChatModel.of(toolCall("reportClaim", NOTICE), toolCall("reportClaim", NOTICE), text("Pronto."));

        Answer answer = noticeAgent.answer(ConversationId.newOne(), new Question("Bateram no meu carro ontem."));

        assertThat(notices.sent)
                .extracting(InMemoryClaimNotices.Sent::key)
                .hasSize(2)
                .containsOnly(notices.sent.getFirst().key());
        assertThat(answer.text()).isEqualTo("Pronto.\n\n" + RECEIPT);
    }

    // The model writes a claim number the tool does not take, copied wrong. The code takes the claim of the
    // conversation, and never the one the model wrote.
    @Test
    void aClaimNumberWrittenByTheModelIsNotTheOneInspected() {
        ConversationId conversation = ConversationId.newOne();
        model = ScriptedChatModel.of(
                toolCall("reportClaim", NOTICE),
                text("Quer a vistoria?"),
                toolCall("scheduleInspection", "{\"claim\": \"7c1e4b2a-9d3f-4e8a-b5c6-1f2a3b4c5d6f\"}"),
                text("Pronto."));

        noticeAgent.answer(conversation, new Question("Bateram no meu carro ontem."));
        noticeAgent.answer(conversation, new Question("Quero a vistoria."));

        assertThat(inspections.started).containsExactly(CLAIM);
    }

    // The model asks for a tool of the other agent, which this one does not have (lesson 12-04): the question of the
    // INC-12 about the tow, answered with the coverage of the policy. Spring AI throws, and the policyholder would read
    // an error. Nothing runs, and the model reads that the tool does not exist here.
    @Test
    void aToolThisAgentDoesNotHaveDoesNotRunAndTheModelReadsWhy() {
        model = ScriptedChatModel.of(
                toolCall(
                        "aurora_policy_checkCoverage",
                        "{\"policyNumber\": \"AUR-2026-000123\", \"coverage\": \"TOW\"}"),
                text("Essa pergunta é do atendimento de dúvidas."));

        Answer answer = noticeAgent.answer(ConversationId.newOne(), new Question("Minha apólice cobre guincho?"));

        assertThat(answer.text()).isEqualTo("Essa pergunta é do atendimento de dúvidas.");
        assertThat(PartnerToolsTest.toolResults(model.prompts().get(1)))
                .containsExactly(
                        "{\"problem\":\"Este atendimento não tem a ferramenta aurora_policy_checkCoverage, e nada"
                                + " foi feito.\",\"instruction\":\"Use só as ferramentas que você recebeu. Se nenhuma serve, diga"
                                + " ao segurado o que você pode fazer.\"}");
    }

    // The model registers the notice, and then insists on a tool past the limit of RN14. The turn goes to a person, and
    // the policyholder still reads the claim that was registered.
    @Test
    void aTurnHandedOffAfterTheNoticeStillTellsTheClaim() {
        model = ScriptedChatModel.of(
                toolCall("reportClaim", NOTICE),
                toolCall("scheduleInspection", "{}"),
                toolCall("scheduleInspection", "{}"),
                toolCall("scheduleInspection", "{}"),
                toolCall("scheduleInspection", "{}"),
                toolCall("scheduleInspection", "{}"),
                toolCall("scheduleInspection", "{}"),
                text("Pronto."));

        Answer answer = noticeAgent.answer(ConversationId.newOne(), new Question("Bateram no meu carro ontem."));

        assertThat(answer.handedOff()).isTrue();
        assertThat(answer.text())
                .isEqualTo(Answer.HAND_OFF.text() + "\n\n" + RECEIPT + "\n\nVistoria pedida para o sinistro " + CLAIM
                        + ".");
        assertThat(inspections.started).containsExactly(CLAIM);
    }
}
