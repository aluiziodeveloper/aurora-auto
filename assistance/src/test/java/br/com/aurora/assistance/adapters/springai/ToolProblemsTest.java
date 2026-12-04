package br.com.aurora.assistance.adapters.springai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.execution.ToolExecutionException;

class ToolProblemsTest {

    private final ToolProblems problems = new ToolProblems();

    // A tool of the assistant with a list of values in its schema, whose port fails. The tools of the policy moved to
    // the policy server in lesson 12-02; this one keeps their shape.
    static final class FailingTools {

        enum Coverage {
            COLLISION,
            GLASS
        }

        @Tool(name = "checkCoverage", description = "Responde se a apólice tem a cobertura.")
        String checkCoverage(String policyNumber, Coverage coverage) {
            throw new IllegalStateException("connection refused: policy-db:5432");
        }
    }

    private final ToolCallback checkCoverage =
            List.of(ToolCallbacks.from(new FailingTools())).getFirst();

    // FLOOD is not in the enum of the schema: the call fails in Spring AI, before the method of the tool.
    @Test
    void argumentsOutsideTheSchemaComeAsAProblem() {
        var failure = catchThrowableOfType(
                ToolExecutionException.class,
                () -> checkCoverage.call("{\"policyNumber\": \"AUR-2026-000123\", \"coverage\": \"FLOOD\"}"));

        assertThat(problems.process(failure))
                .isEqualTo("{\"problem\":\"Os argumentos não seguem o esquema de checkCoverage.\","
                        + "\"instruction\":\"Chame de novo só com os valores do esquema. Se o que o segurado perguntou"
                        + " não está entre eles, não chame a ferramenta: diga que um atendente da Aurora vai"
                        + " confirmar.\"}");
    }

    // Whatever else fails stays in the log: the model reads no Java, no host and no message of an exception.
    @Test
    void anyOtherFailureComesAsAProblemWithoutItsMessage() {
        var failure = catchThrowableOfType(
                ToolExecutionException.class,
                () -> checkCoverage.call("{\"policyNumber\": \"AUR-2026-000123\", \"coverage\": \"GLASS\"}"));

        assertThat(problems.process(failure))
                .isEqualTo("{\"problem\":\"A ferramenta checkCoverage falhou por um erro da Aurora.\","
                        + "\"instruction\":\"Não chame de novo. Diga ao segurado que um atendente da Aurora vai"
                        + " confirmar.\"}");
    }
}
