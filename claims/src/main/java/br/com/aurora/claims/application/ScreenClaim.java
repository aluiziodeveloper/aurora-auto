package br.com.aurora.claims.application;

import br.com.aurora.claims.domain.Claim;
import br.com.aurora.claims.domain.ClaimId;
import br.com.aurora.claims.domain.ClaimNotice;
import br.com.aurora.claims.domain.FraudFacts;
import br.com.aurora.claims.domain.FraudSignals;
import br.com.aurora.claims.domain.RepairEstimate;
import br.com.aurora.claims.domain.ReviewReason;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

/**
 * Use case: look at a claim with the fraud signals of RN16. It gathers the facts through the ports, the signals decide,
 * and the claim is only marked: screening never refuses and never moves the claim.
 */
public final class ScreenClaim {

    private final ClaimRepository claims;
    private final CoverageStarts coverageStarts;
    private final InspectionEstimates inspections;
    private final RepairEstimateRepository estimates;
    private final ClaimEventPublisher publisher;
    private final Clock clock;

    public ScreenClaim(
            ClaimRepository claims,
            CoverageStarts coverageStarts,
            InspectionEstimates inspections,
            RepairEstimateRepository estimates,
            ClaimEventPublisher publisher,
            Clock clock) {
        this.claims = claims;
        this.coverageStarts = coverageStarts;
        this.inspections = inspections;
        this.estimates = estimates;
        this.publisher = publisher;
        this.clock = clock;
    }

    public Set<ReviewReason> screen(ClaimId id) {
        Claim claim = claims.find(id).orElseThrow(() -> new ClaimNotFound(id));
        ClaimNotice notice = claim.notice();
        FraudFacts facts = new FraudFacts(
                coverageStarts.coverageStartOf(notice.policyNumber()),
                notice.eventDate(),
                notice.reportedOn(),
                earlierEventsOfThePolicy(claim),
                inspections.estimateFor(id).orElse(null),
                estimates.findByClaim(id).stream()
                        .filter(RepairEstimate::isCurrent)
                        .map(RepairEstimate::amount)
                        .findFirst()
                        .orElse(null));
        claim.markForReview(FraudSignals.GENERAL_CONDITIONS.signalsFor(facts));
        claims.save(claim);
        publisher.publishPulledFrom(claim, clock.instant());
        return claim.reviewReasons();
    }

    private List<LocalDate> earlierEventsOfThePolicy(Claim claim) {
        return claims.findByPolicy(claim.notice().policyNumber()).stream()
                .filter(other -> !other.equals(claim))
                .map(other -> other.notice().eventDate())
                .toList();
    }
}
