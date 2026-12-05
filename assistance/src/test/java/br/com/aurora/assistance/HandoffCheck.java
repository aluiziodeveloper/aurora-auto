package br.com.aurora.assistance;

import br.com.aurora.assistance.application.AttendConversation;
import br.com.aurora.assistance.application.ConversationAgents;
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
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;

/**
 * Not part of the build: one conversation of a policyholder on the Ollama of the compose (lesson 15-05). It starts with
 * the assistant, goes to the notice agent with the notice, asks the assistant a question in the middle,
 * and the notice agent finishes the notice. Every call prints its time and the tools it asks for; every
 * turn, the agent that kept the conversation.
 */
@SpringBootTest
@Import(TestPolicyServer.class)
class HandoffCheck {

    @TestConfiguration
    static class Setup {

        @Bean
        @Primary
        ChatModel measuredModel(OllamaChatModel ollama) {
            return new ChatModel() {
                @Override
                public ChatResponse call(Prompt prompt) {
                    long start = System.nanoTime();
                    ChatResponse response = ollama.call(prompt);
                    List<String> calls = response.getResults().getFirst().getOutput().getToolCalls().stream()
                            .map(call -> call.name() + " " + call.arguments())
                            .toList();
                    String text = response.getResults().getFirst().getOutput().getText();
                    System.out.printf(
                            "    call: %d in, %d ms, reads %s%s%n",
                            response.getMetadata().getUsage().getPromptTokens(),
                            (System.nanoTime() - start) / 1_000_000,
                            prompt.getInstructions().stream()
                                    .map(message ->
                                            message.getMessageType().name().substring(0, 1))
                                    .collect(Collectors.joining()),
                            calls.isEmpty()
                                    ? ", writes \""
                                            + (text == null ? "" : text.strip().replaceAll("\\s+", " ")) + "\""
                                    : ", asks " + calls);
                    return response;
                }

                @Override
                public ChatOptions getOptions() {
                    return ollama.getOptions();
                }
            };
        }

        // The claims API is not up: the notices stay in memory, and the check prints what the agent sent.
        @Bean
        @Primary
        InMemoryClaimNotices inMemoryClaimNotices() {
            return new InMemoryClaimNotices();
        }
    }

    @Autowired
    AttendConversation attend;

    @Autowired
    ConversationAgents agents;

    @Autowired
    InMemoryClaimNotices notices;

    @Autowired
    InMemoryPolicyRepository policies;

    @Test
    void handsTheConversationOff() {
        policies.save(new Policy(
                PolicyNumber.parse("AUR-2026-000123"),
                LicensePlate.parse("BRA2E19"),
                new CoveragePeriod(LocalDate.parse("2026-01-01"), LocalDate.parse("2026-12-31")),
                AdjustmentFactor.of("1.00"),
                Coverages.of(List.of(new Coverage(CoverageType.COLLISION, new Deductible(Money.of("2500.00")))))));
        ConversationId conversation = ConversationId.newOne();
        for (String message : List.of(
                "Bateram no meu carro ontem e ele não anda. Quero avisar o sinistro.",
                "A apólice é AUR-2026-000123. Ela cobre guincho?",
                "Entendi. Vamos continuar o aviso: a placa é BRA2E19.",
                "Foi ontem.")) {
            System.out.printf("> %s%n", message);
            long start = System.nanoTime();
            String answer = attend.answer(conversation, new Question(message)).text();
            System.out.printf(
                    "  [%s, %d ms] %s%n%n",
                    agents.of(conversation).map(Enum::name).orElse("ASSISTANT"),
                    (System.nanoTime() - start) / 1_000_000,
                    answer.strip().replaceAll("\\s+", " "));
        }
        System.out.printf("  notices sent: %s%n", notices.sent);
    }
}
