package br.com.aurora.claims.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.aurora.claims.adapters.memory.InMemoryClaimRepository;
import br.com.aurora.claims.adapters.memory.InMemoryRepairEstimateRepository;
import br.com.aurora.claims.domain.ClaimEvent.EstimateReplaced;
import br.com.aurora.claims.domain.ClaimId;
import br.com.aurora.claims.domain.EstimateStatus.Authorized;
import br.com.aurora.claims.domain.EstimateStatus.AwaitingAdjuster;
import br.com.aurora.claims.domain.EstimateStatus.Open;
import br.com.aurora.claims.domain.EstimateStatus.Superseded;
import br.com.aurora.claims.domain.IdempotencyKey;
import br.com.aurora.claims.domain.PolicyCover;
import br.com.aurora.claims.domain.RepairEstimate;
import br.com.aurora.claims.domain.RepairEstimateId;
import br.com.aurora.claims.domain.VehicleCondition;
import br.com.aurora.shared.domain.Money;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RepairEstimateUseCasesTest {

    private static final Instant NOW = Instant.parse("2026-11-10T13:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneId.of("America/Sao_Paulo"));

    private final InMemoryClaimRepository claims = new InMemoryClaimRepository();
    private final InMemoryRepairEstimateRepository estimates = new InMemoryRepairEstimateRepository();
    private final List<PublishedEvent> published = new ArrayList<>();

    private final SubmitRepairEstimate submit = new SubmitRepairEstimate(claims, estimates);
    private final ReviseRepairEstimate revise = new ReviseRepairEstimate(estimates, published::add, CLOCK);
    private final AuthorizeRepairEstimate authorize = new AuthorizeRepairEstimate(estimates);
    private final AwaitAdjuster awaitAdjuster = new AwaitAdjuster(estimates);

    private ClaimId aClaim() {
        return new ReportClaim(
                        claims, (number, plate, date) -> PolicyCover.COVERED, (claim, plate) -> {}, event -> {}, CLOCK)
                .report(new ReportClaimCommand(
                        new IdempotencyKey("c3d4e5f6-0718-4a29-b3c4-d5e6f7a8b9c0"),
                        "AUR-2026-000123",
                        "BRA2E19",
                        LocalDate.of(2026, 11, 2),
                        VehicleCondition.DRIVABLE));
    }

    private RepairEstimate stored(RepairEstimateId id) {
        return estimates.find(id).orElseThrow();
    }

    @Test
    void rn11_beforeTheAuthorizationARevisionKeepsTheSameEstimate() {
        RepairEstimateId id = submit.submit(aClaim(), "Oficina Boa Viagem", Money.of("8000.00"));

        assertThat(revise.revise(id, Money.of("8600.00"))).isEqualTo(id);

        assertThat(stored(id).amount()).isEqualTo(Money.of("8600.00"));
        assertThat(published).isEmpty();
    }

    @Test
    void rn11_afterTheAuthorizationARevisionGoesBackToTheAdjustmentAsANewEstimate() {
        ClaimId claim = aClaim();
        RepairEstimateId first = submit.submit(claim, "Oficina Boa Viagem", Money.of("8000.00"));
        authorize.authorize(first);

        RepairEstimateId second = revise.revise(first, Money.of("9400.00"));

        assertThat(second).isNotEqualTo(first);
        assertThat(stored(first).status()).isEqualTo(new Superseded(second));
        assertThat(stored(first).amount()).isEqualTo(Money.of("8000.00"));
        assertThat(stored(second).status()).isEqualTo(new Open());
        assertThat(stored(second).amount()).isEqualTo(Money.of("9400.00"));
        assertThat(published).containsExactly(new PublishedEvent(claim, new EstimateReplaced(first, second), NOW));
    }

    @Test
    void theNewEstimateIsAuthorizedOnItsOwn() {
        RepairEstimateId first = submit.submit(aClaim(), "Oficina Boa Viagem", Money.of("8000.00"));
        authorize.authorize(first);
        RepairEstimateId second = revise.revise(first, Money.of("9400.00"));

        authorize.authorize(second);

        assertThat(stored(second).status()).isEqualTo(new Authorized());
    }

    @Test
    void anEstimateNeedsAClaimThatExists() {
        ClaimId unknown = new ClaimId(UUID.fromString("00000000-0000-0000-0000-000000000009"));

        assertThatThrownBy(() -> submit.submit(unknown, "Oficina Boa Viagem", Money.of("8000.00")))
                .isInstanceOf(ClaimNotFound.class)
                .hasMessage("Unknown claim: 00000000-0000-0000-0000-000000000009");
    }

    // RN02 (lesson 15-09): the request of the assistant parks the estimate; the adjuster's authorization takes it out.
    @Test
    void rn02_theRequestForTheAdjusterParksTheEstimateUntilTheAuthorization() {
        RepairEstimateId id = submit.submit(aClaim(), "Oficina Boa Viagem", Money.of("7800.00"));

        awaitAdjuster.await(id);
        assertThat(stored(id).status()).isEqualTo(new AwaitingAdjuster());
        authorize.authorize(id);

        assertThat(stored(id).status()).isEqualTo(new Authorized());
    }

    @Test
    void anUnknownEstimateDoesNotWait() {
        RepairEstimateId unknown = new RepairEstimateId(UUID.fromString("00000000-0000-0000-0000-0000000000e9"));

        assertThatThrownBy(() -> awaitAdjuster.await(unknown)).isInstanceOf(RepairEstimateNotFound.class);
    }
}
