package br.com.aurora.claims.application;

import br.com.aurora.claims.domain.Claim;
import br.com.aurora.claims.domain.RepairEstimate;
import java.time.Instant;

/** Port: where the claim events go, after the claim is saved. */
public interface ClaimEventPublisher {

    void publish(PublishedEvent event);

    /** Publishes what the claim recorded since the last pull, each event stamped with the same instant. */
    default void publishPulledFrom(Claim claim, Instant occurredAt) {
        claim.pullEvents().forEach(event -> publish(new PublishedEvent(claim.id(), event, occurredAt)));
    }

    /** The same for a repair estimate: its events belong to its claim. */
    default void publishPulledFrom(RepairEstimate estimate, Instant occurredAt) {
        estimate.pullEvents().forEach(event -> publish(new PublishedEvent(estimate.claim(), event, occurredAt)));
    }
}
