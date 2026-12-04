package br.com.aurora.inspection.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import br.com.aurora.inspection.adapters.memory.InMemoryInspectionRepository;
import br.com.aurora.inspection.domain.InspectionId;
import br.com.aurora.shared.domain.Money;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class InspectionUseCasesTest {

    private static final UUID CLAIM = UUID.fromString("00000000-0000-0000-0000-000000000001");

    private final InMemoryInspectionRepository inspections = new InMemoryInspectionRepository();
    private final ScheduleInspection schedule = new ScheduleInspection(inspections);
    private final List<InspectionCompleted> published = new ArrayList<>();
    private final CompleteInspection complete = new CompleteInspection(inspections, published::add);
    private final InspectionQueries queries = new InspectionQueries(inspections);

    @Test
    void aClaimHasOneInspection_schedulingAgainReturnsTheSameOne() {
        InspectionId first = schedule.schedule(CLAIM, "AUR-2026-000123", "BRA2E19");

        assertThat(schedule.schedule(CLAIM, "AUR-2026-000123", "BRA2E19")).isEqualTo(first);
    }

    @Test
    void theCompletedInspectionReportsTheDamageEstimateToItsClaim() {
        InspectionId id = schedule.schedule(CLAIM, "AUR-2026-000123", "BRA2E19");

        assertThat(complete.complete(id, Money.of("47300.00")))
                .isEqualTo(new InspectionReport(CLAIM, Money.of("47300.00")));
        assertThat(inspections.find(id).orElseThrow().damageEstimate()).contains(Money.of("47300.00"));
        assertThat(published).containsExactly(new InspectionCompleted(CLAIM, Money.of("47300.00")));
    }

    @Test
    void otherContextsAskForTheEstimateOnlyOnceTheInspectionIsCompleted() {
        InspectionId id = schedule.schedule(CLAIM, "AUR-2026-000123", "BRA2E19");
        assertThat(queries.damageEstimateFor(CLAIM)).isEmpty();

        complete.complete(id, Money.of("8000.00"));

        assertThat(queries.damageEstimateFor(CLAIM)).contains(Money.of("8000.00"));
    }

    // What the insured may hear: where the inspection is, and not the estimate, which is a fraud signal (RN16).
    @Test
    void theProgressOfTheInspectionIsAskedByTheClaim() {
        assertThat(queries.progressOf(CLAIM, policyNumber -> true)).isEmpty();

        InspectionId id = schedule.schedule(CLAIM, "AUR-2026-000123", "BRA2E19");
        assertThat(queries.progressOf(CLAIM, policyNumber -> true)).contains(InspectionProgress.SCHEDULED);

        complete.complete(id, Money.of("8000.00"));
        assertThat(queries.progressOf(CLAIM, policyNumber -> true)).contains(InspectionProgress.COMPLETED);
    }

    @Test
    void anInspectionIsCompletedOnlyOnce() {
        InspectionId id = schedule.schedule(CLAIM, "AUR-2026-000123", "BRA2E19");
        complete.complete(id, Money.of("47300.00"));

        assertThatIllegalStateException()
                .isThrownBy(() -> complete.complete(id, Money.of("8000.00")))
                .withMessage("An inspection is completed only once");
    }
}
