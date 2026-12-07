package br.com.aurora.assistance;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.assistance.application.AnswerQuestion;
import br.com.aurora.assistance.domain.ConversationId;
import br.com.aurora.assistance.domain.Question;
import br.com.aurora.evals.AgentDataset;
import br.com.aurora.evals.AgentDataset.AgentCase;
import br.com.aurora.evals.EvalGate;
import br.com.aurora.evals.EvalGate.Score;
import br.com.aurora.evals.EvalGate.Verdict;
import br.com.aurora.evals.EvalPolicies;
import br.com.aurora.evals.ToolCallGrader;
import br.com.aurora.evals.ToolCallGrader.Grade;
import br.com.aurora.evals.ToolCallGrader.ToolCall;
import br.com.aurora.policy.adapters.memory.InMemoryPolicyRepository;
import com.github.dockerjava.api.model.Bind;
import com.github.dockerjava.api.model.Volume;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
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
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.testcontainers.ollama.OllamaContainer;

/**
 * The agent evaluation of lesson 17-06, as the regression gate of lesson 17-07: each question of {@link AgentDataset},
 * in a new conversation, to the assistant on an Ollama of its own, started by Testcontainers; the tool calls are graded
 * by {@link ToolCallGrader}, and {@link EvalGate} decides by family. Out of the fast verify and of the integration
 * tests: ./mvnw -Pevals verify, in the Evals job of the CI.
 */
// The deadline of a call is production's (lesson 18-05); the evaluation grades the tools the model chose, and the
// model loading in the CI took 123 s (lesson 17-07).
@SpringBootTest(properties = "aurora.assistance.model.deadline=5m")
@Import(TestPolicyServer.class)
class AgentEvalIT {

    // The models of the assistant: the one that answers, and the one that embeds a question to search the documents.
    static final List<String> MODELS = List.of("qwen3:8b", "embeddinggemma");

    @ServiceConnection
    static final OllamaContainer OLLAMA = startWithModels();

    // The tool calls of the turn, as the model asked for them, without the prefix of the server.
    static final List<ToolCall> CALLS = new ArrayList<>();

    static OllamaContainer startWithModels() {
        OllamaContainer ollama = new OllamaContainer("ollama/ollama:0.40.16");
        // On a dev machine, the models of the Ollama of the compose: the run downloads nothing. In the CI, unset.
        String volume = System.getenv("AURORA_EVAL_OLLAMA_VOLUME");
        if (volume != null) {
            ollama.withCreateContainerCmdModifier(
                    cmd -> cmd.getHostConfig().withBinds(new Bind(volume, new Volume("/root/.ollama"))));
        }
        ollama.start();
        for (String model : MODELS) {
            try {
                if (ollama.execInContainer("ollama", "pull", model).getExitCode() != 0) {
                    throw new IllegalStateException("could not pull " + model);
                }
            } catch (IOException e) {
                throw new IllegalStateException(e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(e);
            }
        }
        return ollama;
    }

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
    void theAgentPassesTheGate() throws IOException {
        EvalPolicies.ALL.forEach(policies::save);
        Map<String, int[]> families = new LinkedHashMap<>();
        List<String> report = new ArrayList<>();
        for (AgentCase c : AgentDataset.cases()) {
            CALLS.clear();
            long start = System.nanoTime();
            answerQuestion.answer(ConversationId.newOne(), new Question(c.question()));
            long seconds = (System.nanoTime() - start) / 1_000_000_000;
            Grade grade = ToolCallGrader.grade(c.expected(), CALLS);
            int[] score = families.computeIfAbsent(c.family(), f -> new int[2]);
            score[0] += grade.passed() ? 1 : 0;
            score[1]++;
            report.add("%s %s %ds  %s".formatted(c.id(), grade.passed() ? "PASS" : "FAIL", seconds, grade.reason()));
        }
        Map<String, Score> scores = new LinkedHashMap<>();
        families.forEach((family, score) -> scores.put(family, new Score(score[0], score[1])));
        Verdict verdict = EvalGate.check(scores);
        scores.forEach((family, score) -> report.add("%s %d/%d".formatted(family, score.passed(), score.total())));
        report.add(verdict.passed() ? "gate: passed" : "gate: failed " + verdict.failures());

        // The report, for the summary of the job.
        report.forEach(System.out::println);
        Files.write(Path.of("target", "agent-eval.txt"), report);
        assertThat(verdict.failures()).isEmpty();
    }
}
