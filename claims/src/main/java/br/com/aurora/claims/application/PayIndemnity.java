package br.com.aurora.claims.application;

import br.com.aurora.claims.domain.Claim;
import br.com.aurora.claims.domain.ClaimId;
import br.com.aurora.shared.domain.Money;
import java.time.Clock;

/** Use case: pay the indemnity of a total loss, once (INC-04). */
public final class PayIndemnity {

    private final ClaimRepository claims;
    private final ClaimEventPublisher publisher;
    private final Clock clock;

    public PayIndemnity(ClaimRepository claims, ClaimEventPublisher publisher, Clock clock) {
        this.claims = claims;
        this.publisher = publisher;
        this.clock = clock;
    }

    public Money pay(ClaimId id) {
        Claim claim = claims.find(id).orElseThrow(() -> new ClaimNotFound(id));
        Money paid = claim.pay();
        claims.save(claim);
        publisher.publishPulledFrom(claim, clock.instant());
        return paid;
    }
}
