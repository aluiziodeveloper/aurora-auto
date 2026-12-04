package br.com.aurora.assistance;

import static br.com.aurora.assistance.adapters.springai.ScriptedChatModel.text;
import static br.com.aurora.assistance.adapters.springai.ScriptedChatModel.toolCall;
import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.assistance.adapters.springai.ScriptedChatModel;
import br.com.aurora.assistance.application.AnswerQuestion;
import br.com.aurora.assistance.domain.Answer;
import br.com.aurora.assistance.domain.ConversationId;
import br.com.aurora.assistance.domain.Question;
import br.com.aurora.policy.adapters.memory.InMemoryPolicyRepository;
import br.com.aurora.policy.domain.AdjustmentFactor;
import br.com.aurora.policy.domain.Coverage;
import br.com.aurora.policy.domain.CoveragePeriod;
import br.com.aurora.policy.domain.CoverageType;
import br.com.aurora.policy.domain.Coverages;
import br.com.aurora.policy.domain.Deductible;
import br.com.aurora.policy.domain.LicensePlate;
import br.com.aurora.policy.domain.Policy;
import br.com.aurora.policy.domain.PolicyNumber;
import br.com.aurora.shared.domain.Money;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;

/**
 * The model asks the policy through checkCoverage (lesson 08-03) and listCoverages (lesson 08-05), and the answer of the
 * policy reaches it. Since lesson 12-02, the tools are the ones of the policy server, through the MCP client: the name
 * has the prefix of the connection, and the answer comes inside the content list of the result.
 */
@SpringBootTest
@Import(TestPolicyServer.class)
class CoverageToolTest {

    static ScriptedChatModel model = script();

    static ScriptedChatModel script() {
        return ScriptedChatModel.of(
                toolCall(
                        "aurora_policy_checkCoverage",
                        "{\"policyNumber\": \"AUR-2026-000123\", \"coverage\": \"GLASS\"}"),
                text("A sua apólice não cobre vidros."));
    }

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

    @Autowired
    InMemoryPolicyRepository policies;

    @BeforeEach
    void aPolicyWithCollisionOnly() {
        model = script();
        policies.save(new Policy(
                PolicyNumber.parse("AUR-2026-000123"),
                LicensePlate.parse("BRA2E19"),
                new CoveragePeriod(
                        LocalDate.now().minusMonths(6), LocalDate.now().plusMonths(6)),
                AdjustmentFactor.of("1.00"),
                Coverages.of(List.of(new Coverage(CoverageType.COLLISION, new Deductible(Money.of("2500.00")))))));
    }

    @Test
    void theAnswerOfThePolicyReachesTheModelNamingTheCoverage() {
        Answer answer = answerQuestion.answer(
                ConversationId.newOne(), new Question("A minha apólice AUR-2026-000123 cobre a troca de vidros?"));

        assertThat(model.prompts()).hasSize(2);
        assertThat(toolResults(model.prompts().get(1)))
                .containsExactly(
                        "[{\"text\":\"{\\\"answer\\\":{\\\"policyNumber\\\":\\\"AUR-2026-000123\\\","
                                + "\\\"coverage\\\":\\\"GLASS\\\",\\\"status\\\":\\\"NOT_COVERED\\\",\\\"deductible\\\":null}}\"}]");
        assertThat(answer.text()).isEqualTo("A sua apólice não cobre vidros.");
    }

    @Test
    void theOpenQuestionGoesToTheListOfTheCoveragesInOneCall() {
        model = ScriptedChatModel.of(
                toolCall("aurora_policy_listCoverages", "{\"policyNumber\": \"AUR-2026-000123\"}"),
                text("A sua apólice tem a cobertura de colisão, com franquia de R$ 2.500,00."));

        answerQuestion.answer(
                ConversationId.newOne(), new Question("Quais coberturas a minha apólice AUR-2026-000123 tem?"));

        assertThat(model.prompts()).hasSize(2);
        assertThat(toolResults(model.prompts().get(1)))
                .containsExactly("[{\"text\":\"{\\\"answer\\\":{\\\"policyNumber\\\":\\\"AUR-2026-000123\\\","
                        + "\\\"status\\\":\\\"IN_FORCE\\\",\\\"coverages\\\":[{\\\"coverage\\\":\\\"COLLISION\\\","
                        + "\\\"deductible\\\":2500.00}]}}\"}]");
    }

    // The server checks the arguments against its schema and refuses FLOOD with isError, in English; the client of
    // Spring AI turns the refusal into an exception, and ToolProblems into a problem with no English (12-02).
    @Test
    void anArgumentOutsideTheSchemaIsRefusedByTheServerAndReachesTheModelAsAProblem() {
        model = ScriptedChatModel.of(
                toolCall(
                        "aurora_policy_checkCoverage",
                        "{\"policyNumber\": \"AUR-2026-000123\", \"coverage\": \"FLOOD\"}"),
                text("Um atendente da Aurora vai confirmar."));

        answerQuestion.answer(ConversationId.newOne(), new Question("A minha apólice AUR-2026-000123 cobre enchente?"));

        assertThat(toolResults(model.prompts().get(1)))
                .containsExactly(
                        "{\"problem\":\"A ferramenta aurora_policy_checkCoverage falhou por um erro da Aurora.\","
                                + "\"instruction\":\"Não chame de novo. Diga ao segurado que um atendente da Aurora vai"
                                + " confirmar.\"}");
    }

    // The five coverages of the Aurora, and OTHER for anything else (lesson 08-06).
    @Test
    void theSchemaOffersTheCoveragesOfTheAuroraAndOther() {
        answerQuestion.answer(ConversationId.newOne(), new Question("A minha apólice cobre vidros?"));

        var options = (ToolCallingChatOptions)
                Objects.requireNonNull(model.prompts().getFirst().getOptions());
        String schema = Objects.requireNonNull(options.getToolCallbacks()).stream()
                .filter(tool -> tool.getToolDefinition().name().equals("aurora_policy_checkCoverage"))
                .findFirst()
                .orElseThrow()
                .getToolDefinition()
                .inputSchema();
        assertThat(schema.replaceAll("\\s", ""))
                .contains("\"enum\":[\"COLLISION\",\"THEFT\",\"FIRE\",\"GLASS\",\"THIRD_PARTY\",\"OTHER\"]");
    }

    // The decisions measured by ToolDescriptionsCheck (lesson 08-05): each status explained, and no number to copy. An
    // unknown policy is a problem now, and not a status (lesson 08-06).
    @Test
    void theDescriptionsExplainTheStatusAndOfferNoNumberToCopy() {
        answerQuestion.answer(ConversationId.newOne(), new Question("A minha apólice cobre vidros?"));

        var options = (ToolCallingChatOptions)
                Objects.requireNonNull(model.prompts().getFirst().getOptions());
        for (var tool : Objects.requireNonNull(options.getToolCallbacks())) {
            var definition = tool.getToolDefinition();
            // The tools of the policy; authorizeRepair speaks of a repair estimate (lesson 08-10).
            if (!definition.name().equals("aurora_policy_checkCoverage")
                    && !definition.name().equals("aurora_policy_listCoverages")) {
                continue;
            }
            assertThat(definition.description())
                    .contains("OUTSIDE_PERIOD (a apólice não está vigente hoje")
                    .doesNotContain("UNKNOWN_POLICY");
            assertThat(definition.inputSchema())
                    .contains("Nunca use um número que o segurado não escreveu")
                    .doesNotContainPattern("AUR-\\d{4}-\\d{6}");
        }
    }

    private static List<String> toolResults(Prompt prompt) {
        return prompt.getInstructions().stream()
                .filter(ToolResponseMessage.class::isInstance)
                .map(ToolResponseMessage.class::cast)
                .flatMap(message -> message.getResponses().stream())
                .map(ToolResponseMessage.ToolResponse::responseData)
                .toList();
    }
}
