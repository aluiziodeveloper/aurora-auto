package br.com.aurora.assistance.adapters.springai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import br.com.aurora.assistance.application.CheckCoverage;
import br.com.aurora.assistance.application.ListCoverages;
import br.com.aurora.assistance.domain.CoverageList;
import java.time.Clock;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.execution.ToolExecutionException;

class ToolProblemsTest {

    private final ToolProblems problems = new ToolProblems();

    private final ToolCallback checkCoverage = List.of(ToolCallbacks.from(new CoverageTools(
                    new CheckCoverage(
                            (policy, coverage, date) -> {
                                throw new IllegalStateException("connection refused: policy-db:5432");
                            },
                            Clock.systemUTC()),
                    new ListCoverages(
                            (policy, date) -> new CoverageList(policy, CoverageList.Status.UNKNOWN_POLICY, List.of()),
                            Clock.systemUTC()))))
            .stream()
            .filter(tool -> tool.getToolDefinition().name().equals("checkCoverage"))
            .findFirst()
            .orElseThrow();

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
