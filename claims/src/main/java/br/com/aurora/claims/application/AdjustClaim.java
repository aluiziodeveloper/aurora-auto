package br.com.aurora.claims.application;

import br.com.aurora.claims.domain.Claim;
import br.com.aurora.claims.domain.ClaimId;
import br.com.aurora.claims.domain.ClaimNotice;
import br.com.aurora.shared.domain.Money;
import java.time.Clock;

/**
 * Use case: the adjustment. The inspection's estimate goes to the claim, the policy context assesses it, and the claim
 * follows the arrow of the assessment (RN07). The rules are the policy's and the claim's. Lesson 15-07 (INC-15): the
 * claim is screened with the signals of RN16 first; a claim marked for review waits in adjustment for a person.
 */
public final class AdjustClaim {

    private final ClaimRepository claims;
    private final ScreenClaim screenClaim;
    private final PolicyAssessments policies;
    private final ClaimEventPublisher publisher;
    private final Clock clock;

    public AdjustClaim(
            ClaimRepository claims,
            ScreenClaim screenClaim,
            PolicyAssessments policies,
            ClaimEventPublisher publisher,
            Clock clock) {
        this.claims = claims;
        this.screenClaim = screenClaim;
        this.policies = policies;
        this.publisher = publisher;
        this.clock = clock;
    }

    public void adjust(ClaimId id, Money inspectionEstimate) {
        // In INC-15, the total loss was declared and nothing looked at the signals; the screening only marks the claim.
        screenClaim.screen(id);
        Claim claim = claims.find(id).orElseThrow(() -> new ClaimNotFound(id));
        claim.estimate(inspectionEstimate);
        ClaimNotice notice = claim.notice();
        claim.adjust(policies.assess(notice.policyNumber(), notice.eventDate(), inspectionEstimate));
        claims.save(claim);
        publisher.publishPulledFrom(claim, clock.instant());
    }
}
