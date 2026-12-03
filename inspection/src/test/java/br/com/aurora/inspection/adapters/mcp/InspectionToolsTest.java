package br.com.aurora.inspection.adapters.mcp;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.inspection.adapters.memory.InMemoryInspectionRepository;
import br.com.aurora.inspection.application.ScheduleInspection;
import org.junit.jupiter.api.Test;

/**
 * The first tool with no module 08 behind it: the catalog is written now, with the lessons of module 08. The answer
 * names the claim it speaks of (INC-08), and a code the model cannot use is a problem with no code to try (08-06).
 */
class InspectionToolsTest {

    static final String CLAIM = "7c9e6679-7425-40de-944b-e07fc1f90ae7";

    InMemoryInspectionRepository inspections = new InMemoryInspectionRepository();
    InspectionTools tools = new InspectionTools(new ScheduleInspection(inspections));

    @Test
    void theInspectionOfAClaimIsScheduled() {
        assertThat(tools.scheduleInspection(CLAIM, "BRA2E19"))
                .isInstanceOfSatisfying(
                        ToolResult.Answer.class,
                        answer -> assertThat(answer.answer())
                                .isInstanceOfSatisfying(ScheduledInspection.class, scheduled -> {
                                    assertThat(scheduled.claimId()).isEqualTo(CLAIM);
                                    assertThat(scheduled.status()).isEqualTo(ScheduledInspection.Status.SCHEDULED);
                                }));
    }

    // A claim has one inspection (lesson 05-05): asking again is the same answer, and not a second inspection.
    @Test
    void askingAgainIsTheSameInspection() {
        ToolResult<ScheduledInspection> first = tools.scheduleInspection(CLAIM, "BRA2E19");

        assertThat(tools.scheduleInspection(CLAIM, "BRA2E19")).isEqualTo(first);
    }

    @Test
    void aMalformedClaimCodeIsAProblemWithNoCodeToTry() {
        assertThat(tools.scheduleInspection("SIN-2026-0042", "BRA2E19"))
                .isEqualTo(new ToolResult.Problem<>(
                        "SIN-2026-0042 não é um código de sinistro: ele tem 36 caracteres, com letras, números e"
                                + " hífens.",
                        "Use o código que o aviso do sinistro devolveu. Não tente outro código."));
    }
}
