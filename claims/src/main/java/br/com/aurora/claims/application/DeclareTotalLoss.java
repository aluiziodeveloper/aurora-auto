package br.com.aurora.claims.application;

import br.com.aurora.claims.domain.Claim;
import br.com.aurora.claims.domain.ClaimId;
import java.time.Clock;

/**
 * Use case: the adjuster declares the total loss the adjustment proposed (RN02, lesson 15-10). The indemnity is the one
 * the policy assessed; the adjuster decides, and does not write the amount. Once: a second declaration is refused.
 */
public final class DeclareTotalLoss {

    private final ClaimRepository claims;
    private final ClaimEventPublisher publisher;
    private final Clock clock;

    public DeclareTotalLoss(ClaimRepository claims, ClaimEventPublisher publisher, Clock clock) {
        this.claims = claims;
        this.publisher = publisher;
        this.clock = clock;
    }

    public void declare(ClaimId id) {
        Claim claim = claims.find(id).orElseThrow(() -> new ClaimNotFound(id));
        claim.declareTotalLoss();
        claims.save(claim);
        publisher.publishPulledFrom(claim, clock.instant());
    }
}
