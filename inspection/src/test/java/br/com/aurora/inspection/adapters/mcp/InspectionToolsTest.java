package br.com.aurora.inspection.adapters.mcp;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.inspection.adapters.memory.InMemoryInspectionRepository;
import br.com.aurora.inspection.application.InspectionQueries;
import br.com.aurora.inspection.application.ScheduleInspection;
import br.com.aurora.inspection.domain.Inspection;
import br.com.aurora.inspection.domain.InspectionId;
import br.com.aurora.shared.domain.Money;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * The first tool with no module 08 behind it: the catalog is written now, with the lessons of module 08. It only reads:
 * scheduling belongs to the claims context, which moves the claim to inspection first (RN07, lesson 11-05).
 */
class InspectionToolsTest {

    static final String CLAIM = "7c9e6679-7425-40de-944b-e07fc1f90ae7";

    InMemoryInspectionRepository inspections = new InMemoryInspectionRepository();
    InspectionTools tools = new InspectionTools(new InspectionQueries(inspections), policyNumber -> true);

    @Test
    void aScheduledInspectionSaysSoAndNamesItsClaim() {
        new ScheduleInspection(inspections).schedule(UUID.fromString(CLAIM), "AUR-2026-000123", "BRA2E19");

        assertThat(tools.inspectionStatus(CLAIM))
                .isEqualTo(new ToolResult.Answer<>(new InspectionStatus(CLAIM, InspectionStatus.Status.SCHEDULED)));
    }

    // Completed, and no amount: the estimate of the inspection is a fraud signal against the estimate of the shop
    // (RN16).
    @Test
    void aCompletedInspectionSaysSoWithNoAmount() {
        inspections.save(completed());

        assertThat(tools.inspectionStatus(CLAIM))
                .isEqualTo(new ToolResult.Answer<>(new InspectionStatus(CLAIM, InspectionStatus.Status.COMPLETED)));
    }

    @Test
    void aClaimWithNoInspectionIsAProblemAndNotAStatus() {
        assertThat(tools.inspectionStatus(CLAIM))
                .isEqualTo(new ToolResult.Problem<>(
                        "O sinistro " + CLAIM + " ainda não tem vistoria.",
                        "Diga ao segurado que a vistoria ainda não foi agendada. Não prometa data."));
    }

    @Test
    void aMalformedClaimCodeIsAProblemWithNoCodeToTry() {
        assertThat(tools.inspectionStatus("SIN-2026-0042"))
                .isEqualTo(new ToolResult.Problem<>(
                        "SIN-2026-0042 não é um código de sinistro: ele tem 36 caracteres, com letras, números e"
                                + " hífens.",
                        "Peça ao segurado para conferir o código do sinistro. Não tente outro código."));
    }

    private static Inspection completed() {
        Inspection inspection = Inspection.schedule(
                new InspectionId(UUID.randomUUID()), UUID.fromString(CLAIM), "AUR-2026-000123", "BRA2E19");
        inspection.complete(Money.of("8000.00"));
        return inspection;
    }
}
