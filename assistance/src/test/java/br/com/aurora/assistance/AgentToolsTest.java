package br.com.aurora.assistance;

import static br.com.aurora.assistance.adapters.springai.ScriptedChatModel.text;
import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.assistance.adapters.springai.ScriptedChatModel;
import br.com.aurora.assistance.application.AnswerQuestion;
import br.com.aurora.assistance.domain.ConversationId;
import br.com.aurora.assistance.domain.Question;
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
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;

/**
 * The assistant connected to every server of the Aurora and to the partners: the model gets only the tools of the
 * work of the agent, by name (ADR 0007, decision 5; INC-12; lesson 12-04).
 */
@SpringBootTest
@Import({TestPolicyServer.class, TestAuroraServers.class, TestPartners.class})
class AgentToolsTest {

    static ScriptedChatModel model = ScriptedChatModel.of(text("Vou verificar."));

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
    void aScriptThatOnlyAnswers() {
        model = ScriptedChatModel.of(text("Vou verificar."));
    }

    // The assistant answers questions: it reads the policy, the documents, the inspection and the estimate of the
    // shop, and asks for the authorization of a repair under RN02 (module 08). It never writes in a server. A notice
    // goes to the notice agent (15-05).
    @Test
    void theAssistantGetsOnlyTheToolsOfItsWork() {
        answerQuestion.answer(ConversationId.newOne(), new Question("Em que pé está a vistoria do meu carro?"));

        assertThat(PartnerToolsTest.toolNames(model.prompts().getFirst()))
                .containsExactlyInAnyOrder(
                        "conversation_search",
                        "authorizeRepair",
                        "consultDocuments",
                        "requestShopEstimate",
                        "aurora_policy_checkCoverage",
                        "aurora_policy_listCoverages",
                        "aurora_inspection_inspectionStatus",
                        "handOffToNotice");
    }
}
