package br.com.aurora.claims.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.aurora.claims.adapters.memory.InMemoryClaimRepository;
import br.com.aurora.claims.adapters.memory.InMemoryRepairEstimateRepository;
import br.com.aurora.claims.domain.Claim;
import br.com.aurora.claims.domain.ClaimEvent.ClaimReported;
import br.com.aurora.claims.domain.ClaimEvent.IndemnityPaid;
import br.com.aurora.claims.domain.ClaimEvent.MarkedForReview;
import br.com.aurora.claims.domain.ClaimEvent.RepairApproved;
import br.com.aurora.claims.domain.ClaimEvent.TotalLossDeclared;
import br.com.aurora.claims.domain.ClaimId;
import br.com.aurora.claims.domain.ClaimStatus.InAdjustment;
import br.com.aurora.claims.domain.ClaimStatus.InInspection;
import br.com.aurora.claims.domain.ClaimStatus.Indemnified;
import br.com.aurora.claims.domain.ClaimStatus.RepairAuthorized;
import br.com.aurora.claims.domain.ClaimStatus.TotalLoss;
import br.com.aurora.claims.domain.ClaimStatus.TotalLossProposed;
import br.com.aurora.claims.domain.IdempotencyKey;
import br.com.aurora.claims.domain.PolicyAssessment;
import br.com.aurora.claims.domain.PolicyCover;
import br.com.aurora.claims.domain.ReviewReason;
import br.com.aurora.claims.domain.VehicleCondition;
import br.com.aurora.shared.domain.Money;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** From the notice to the payment, through the use cases, with fakes for every port. */
class AdjustmentFlowTest {

    private static final Clock CLOCK =
            Clock.fixed(Instant.parse("2026-11-03T12:00:00Z"), ZoneId.of("America/Sao_Paulo"));

    private final InMemoryClaimRepository claims = new InMemoryClaimRepository();
    private final List<PublishedEvent> published = new ArrayList<>();
    private final List<UUID> inspectionsAsked = new ArrayList<>();

    private final ReportClaim reportClaim = new ReportClaim(
            claims, (number, plate, date) -> PolicyCover.COVERED, (claim, plate) -> {}, published::add, CLOCK);
    private final StartInspection startInspection =
            new StartInspection(claims, (claim, policyNumber, plate) -> inspectionsAsked.add(claim.value()));

    /** The fake of the policy context: 58,400.00 of reference, 2,500.00 of deductible, RN08 at 75%. */
    private final PolicyAssessments policy = (number, date, estimate) -> estimate.isLessThan(Money.of("43800.00"))
            ? new PolicyAssessment.RepairIndemnity(estimate.minus(Money.of("2500.00")))
            : new PolicyAssessment.TotalLossIndemnity(Money.of("58400.00"));

    /** The policy started on 2026-01-10, as in every lesson of the course; INC-15 moves it. */
    private LocalDate coverageStart = LocalDate.of(2026, 1, 10);

    private final ScreenClaim screenClaim = new ScreenClaim(
            claims,
            policyNumber -> coverageStart,
            claim -> Optional.empty(),
            new InMemoryRepairEstimateRepository(),
            published::add,
            CLOCK);

    private final AdjustClaim adjustClaim = new AdjustClaim(claims, screenClaim, policy, published::add, CLOCK);
    private final PayIndemnity payIndemnity = new PayIndemnity(claims, published::add, CLOCK);
    private final DeclareTotalLoss declareTotalLoss = new DeclareTotalLoss(claims, published::add, CLOCK);

    private ClaimId aReportedClaim() {
        return reportClaim.report(new ReportClaimCommand(
                new IdempotencyKey("7d1e2f3a-4b5c-4d6e-8f90-a1b2c3d4e5f6"),
                "AUR-2026-000123",
                "BRA2E19",
                LocalDate.of(2026, 11, 2),
                VehicleCondition.DRIVABLE));
    }

    @Test
    void startingTheInspectionAsksTheInspectionContext() {
        ClaimId id = aReportedClaim();

        startInspection.start(id);

        assertThat(claims.find(id).orElseThrow().status()).isEqualTo(new InInspection());
        assertThat(inspectionsAsked).containsExactly(id.value());
    }

    @Test
    void rn07_theAssessmentOfThePolicyDecidesTheArrowOutOfAdjustment() {
        ClaimId id = aReportedClaim();
        startInspection.start(id);

        adjustClaim.adjust(id, Money.of("8000.00"));

        assertThat(claims.find(id).orElseThrow().status()).isEqualTo(new RepairAuthorized(Money.of("5500.00")));
        assertThat(published)
                .extracting(PublishedEvent::event)
                .hasExactlyElementsOfTypes(ClaimReported.class, RepairApproved.class);
    }

    @Test
    void inc04_aSecondPaymentIsRefusedAndPublishesNothing() {
        ClaimId id = aReportedClaim();
        startInspection.start(id);
        adjustClaim.adjust(id, Money.of("47300.00"));
        declareTotalLoss.declare(id);
        assertThat(payIndemnity.pay(id)).isEqualTo(Money.of("58400.00"));

        assertThatThrownBy(() -> payIndemnity.pay(id))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("a claim Indemnified cannot be paid");

        assertThat(claims.find(id).orElseThrow().status()).isEqualTo(new Indemnified(Money.of("58400.00")));
        assertThat(published)
                .extracting(PublishedEvent::event)
                .hasExactlyElementsOfTypes(ClaimReported.class, TotalLossDeclared.class, IndemnityPaid.class);
    }

    // RN02 (lesson 15-10): a clean claim, with no signal, and an estimate of a total loss. The adjustment proposes it,
    // nothing is paid, and the adjuster's declaration is the one that publishes the total loss.
    @Test
    void rn02_aCleanTotalLossWaitsForTheAdjusterBeforeThePayment() {
        ClaimId id = aReportedClaim();
        startInspection.start(id);

        adjustClaim.adjust(id, Money.of("47300.00"));

        assertThat(claims.find(id).orElseThrow().status()).isEqualTo(new TotalLossProposed(Money.of("58400.00")));
        assertThatThrownBy(() -> payIndemnity.pay(id)).isInstanceOf(IllegalStateException.class);
        assertThat(published).extracting(PublishedEvent::event).hasExactlyElementsOfTypes(ClaimReported.class);

        declareTotalLoss.declare(id);

        assertThat(claims.find(id).orElseThrow().status()).isEqualTo(new TotalLoss(Money.of("58400.00")));
        assertThat(published)
                .extracting(PublishedEvent::event)
                .hasExactlyElementsOfTypes(ClaimReported.class, TotalLossDeclared.class);
    }

    // INC-15 (lessons 15-01 and 15-07): a policy that began three days before the accident, and an estimate of a total
    // loss. The adjustment screens the claim with the signals of RN16 first; marked, it waits in adjustment for a
    // person.
    @Test
    void inc15_theAdjustmentScreensTheClaimBeforeTheArrow() {
        coverageStart = LocalDate.of(2026, 10, 30);
        ClaimId id = aReportedClaim();
        startInspection.start(id);

        adjustClaim.adjust(id, Money.of("47300.00"));

        Claim claim = claims.find(id).orElseThrow();
        assertThat(claim.reviewReasons()).containsExactly(ReviewReason.EARLY_NOTICE);
        assertThat(claim.status()).isEqualTo(new InAdjustment(Money.of("47300.00")));
        assertThat(published)
                .extracting(PublishedEvent::event)
                .hasExactlyElementsOfTypes(ClaimReported.class, MarkedForReview.class);
    }

    @Test
    void anUnknownClaimIsRefusedByName() {
        ClaimId unknown = new ClaimId(UUID.fromString("00000000-0000-0000-0000-000000000009"));

        assertThatThrownBy(() -> adjustClaim.adjust(unknown, Money.of("8000.00")))
                .isInstanceOf(ClaimNotFound.class)
                .hasMessage("Unknown claim: 00000000-0000-0000-0000-000000000009");
    }
}
