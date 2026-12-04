package br.com.aurora.claims.application;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.claims.adapters.memory.InMemoryClaimRepository;
import br.com.aurora.claims.adapters.memory.InMemoryRepairEstimateRepository;
import br.com.aurora.claims.domain.ClaimEvent.MarkedForReview;
import br.com.aurora.claims.domain.ClaimId;
import br.com.aurora.claims.domain.ClaimStatus.InInspection;
import br.com.aurora.claims.domain.IdempotencyKey;
import br.com.aurora.claims.domain.PolicyCover;
import br.com.aurora.claims.domain.RepairEstimateId;
import br.com.aurora.claims.domain.ReviewReason;
import br.com.aurora.claims.domain.VehicleCondition;
import br.com.aurora.shared.domain.Money;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ScreenClaimTest {

    private static final Instant NOW = Instant.parse("2026-11-10T13:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneId.of("America/Sao_Paulo"));
    private static final String POLICY = "AUR-2026-000123";

    private final InMemoryClaimRepository claims = new InMemoryClaimRepository();
    private final InMemoryRepairEstimateRepository estimates = new InMemoryRepairEstimateRepository();
    private final Map<ClaimId, Money> inspectionEstimates = new HashMap<>();
    private final List<PublishedEvent> published = new ArrayList<>();

    /** The policy started on 2026-01-10, as in every lesson of the course. */
    private final ScreenClaim screen = new ScreenClaim(
            claims,
            policy -> LocalDate.of(2026, 1, 10),
            claim -> Optional.ofNullable(inspectionEstimates.get(claim)),
            estimates,
            published::add,
            CLOCK);

    private ClaimId aClaimOn(LocalDate eventDate, String key) {
        return new ReportClaim(
                        claims, (number, plate, date) -> PolicyCover.COVERED, (claim, plate) -> {}, e -> {}, CLOCK)
                .report(new ReportClaimCommand(
                        new IdempotencyKey(key), POLICY, "BRA2E19", eventDate, VehicleCondition.DRIVABLE));
    }

    @Test
    void aCleanClaimGetsNoReasonAndPublishesNothing() {
        ClaimId id = aClaimOn(LocalDate.of(2026, 11, 2), "clean");

        assertThat(screen.screen(id)).isEmpty();
        assertThat(published).isEmpty();
    }

    @Test
    void rn16_theShopEstimateAboveTheInspectionAndTheRepeatedClaimsMarkTheClaim() {
        aClaimOn(LocalDate.of(2026, 3, 1), "earlier-1");
        aClaimOn(LocalDate.of(2026, 7, 15), "earlier-2");
        ClaimId id = aClaimOn(LocalDate.of(2026, 11, 2), "this-one");
        inspectionEstimates.put(id, Money.of("8000.00"));
        new SubmitRepairEstimate(claims, estimates).submit(id, "Oficina Boa Viagem", Money.of("9800.00"));

        Set<ReviewReason> reasons = screen.screen(id);

        assertThat(reasons)
                .containsExactlyInAnyOrder(ReviewReason.ESTIMATE_ABOVE_INSPECTION, ReviewReason.REPEATED_CLAIMS);
        assertThat(published)
                .containsExactly(new PublishedEvent(
                        id,
                        new MarkedForReview(
                                Set.of(ReviewReason.ESTIMATE_ABOVE_INSPECTION, ReviewReason.REPEATED_CLAIMS)),
                        NOW));
        assertThat(claims.find(id).orElseThrow().reviewReasons()).isEqualTo(reasons);
    }

    @Test
    void rn16_onlyTheCurrentEstimateCounts() {
        ClaimId id = aClaimOn(LocalDate.of(2026, 11, 2), "revised");
        inspectionEstimates.put(id, Money.of("8000.00"));
        RepairEstimateId first =
                new SubmitRepairEstimate(claims, estimates).submit(id, "Oficina Boa Viagem", Money.of("9800.00"));
        new AuthorizeRepairEstimate(estimates).authorize(first);
        new ReviseRepairEstimate(estimates, e -> {}, CLOCK).revise(first, Money.of("9000.00"));

        assertThat(screen.screen(id)).isEmpty();
    }

    @Test
    void rn16_aSignalNeverMovesTheClaim() {
        ClaimId id = aClaimOn(LocalDate.of(2026, 1, 12), "early");
        new StartInspection(claims, (claim, policyNumber, plate) -> {}).start(id);

        // Reported on 2026-11-10, by the clock: an event in January is also a late notice. The signals add up.
        assertThat(screen.screen(id)).containsExactly(ReviewReason.LATE_NOTICE, ReviewReason.EARLY_NOTICE);
        assertThat(claims.find(id).orElseThrow().status()).isEqualTo(new InInspection());
    }
}
