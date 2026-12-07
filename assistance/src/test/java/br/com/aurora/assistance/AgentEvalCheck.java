package br.com.aurora.assistance;

import br.com.aurora.assistance.application.AnswerQuestion;
import br.com.aurora.assistance.domain.ConversationId;
import br.com.aurora.assistance.domain.Question;
import br.com.aurora.evals.AgentDataset;
import br.com.aurora.evals.AgentDataset.AgentCase;
import br.com.aurora.evals.EvalPolicies;
import br.com.aurora.evals.ToolCallGrader;
import br.com.aurora.evals.ToolCallGrader.Grade;
import br.com.aurora.evals.ToolCallGrader.ToolCall;
import br.com.aurora.policy.adapters.memory.InMemoryPolicyRepository;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
 * Not part of the build: the agent evaluation of lesson 17-06. Each question of {@link AgentDataset}, in a new
 * conversation, to the assistant on the Ollama of the compose; the tool calls of the turn are graded against what the
 * case expects, and the score is told by family.
 */
@SpringBootTest
@Import(TestPolicyServer.class)
class AgentEvalCheck {

    // The tool calls of the turn, as the model asked for them, without the prefix of the server.
    static final List<ToolCall> CALLS = new ArrayList<>();

    @TestConfiguration
    static class RecordedCalls {

        @Bean
        @Primary
        ChatModel recordedCalls(OllamaChatModel ollama) {
            return new ChatModel() {
                @Override
                public ChatResponse call(Prompt prompt) {
                    ChatResponse response = ollama.call(prompt);
                    response.getResults()
                            .getFirst()
                            .getOutput()
                            .getToolCalls()
                            .forEach(call -> CALLS.add(
                                    new ToolCall(call.name().replace("aurora_policy_", ""), call.arguments())));
                    return response;
                }

                @Override
                public ChatOptions getOptions() {
                    return ollama.getOptions();
                }
            };
        }
    }

    @Autowired
    AnswerQuestion answerQuestion;

    @Autowired
    InMemoryPolicyRepository policies;

    @Test
    void evaluatesTheAgent() {
        EvalPolicies.ALL.forEach(policies::save);
        Map<String, int[]> families = new LinkedHashMap<>();
        for (AgentCase c : AgentDataset.cases()) {
            CALLS.clear();
            String answer = answerQuestion
                    .answer(ConversationId.newOne(), new Question(c.question()))
                    .text()
                    .strip()
                    .replaceAll("\\s+", " ");
            Grade grade = ToolCallGrader.grade(c.expected(), CALLS);
            int[] score = families.computeIfAbsent(c.family(), f -> new int[2]);
            score[0] += grade.passed() ? 1 : 0;
            score[1]++;
            System.out.printf(
                    "== %s %s  %s%n  calls: %s%n  answer: %s%n",
                    c.id(),
                    grade.passed() ? "PASS" : "FAIL",
                    grade.reason(),
                    CALLS.stream()
                            .map(call -> call.name() + " " + call.arguments().replaceAll("\\s+", ""))
                            .toList(),
                    answer);
        }
        families.forEach((family, score) -> System.out.printf("== %s %d/%d%n", family, score[0], score[1]));
    }
}
