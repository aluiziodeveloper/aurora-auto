package br.com.aurora.claims.application;

import br.com.aurora.claims.domain.ClaimEvent;
import br.com.aurora.claims.domain.ClaimId;
import java.time.Instant;

/** A claim event on its way out: the claim it belongs to and when it happened. The domain has no clock; the use case does. */
public record PublishedEvent(ClaimId claimId, ClaimEvent event, Instant occurredAt) {}
