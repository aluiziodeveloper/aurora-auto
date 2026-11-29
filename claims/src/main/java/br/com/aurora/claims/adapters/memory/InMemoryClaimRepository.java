package br.com.aurora.claims.adapters.memory;

import br.com.aurora.claims.application.ClaimRepository;
import br.com.aurora.claims.application.DuplicateIdempotencyKey;
import br.com.aurora.claims.domain.Claim;
import br.com.aurora.claims.domain.ClaimId;
import br.com.aurora.claims.domain.IdempotencyKey;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Adapter: the claims in memory. The use case tests use it as their fake, so it keeps the promises of the port that a
 * database keeps: it stores a copy, so a change counts only when saved, and it refuses a repeated idempotency key in
 * the same step that saves, like a unique constraint.
 */
public final class InMemoryClaimRepository implements ClaimRepository {

    private final Map<ClaimId, Claim> claims = new HashMap<>();

    @Override
    public ClaimId nextId() {
        return new ClaimId(UUID.randomUUID());
    }

    @Override
    public synchronized void save(Claim claim) {
        Optional<Claim> sameKey = findByIdempotencyKey(claim.notice().key());
        if (sameKey.isPresent() && !sameKey.get().equals(claim)) {
            throw new DuplicateIdempotencyKey(claim.notice().key());
        }
        claims.put(claim.id(), copyOf(claim));
    }

    @Override
    public synchronized Optional<Claim> find(ClaimId id) {
        return Optional.ofNullable(claims.get(id)).map(InMemoryClaimRepository::copyOf);
    }

    @Override
    public synchronized Optional<Claim> findByIdempotencyKey(IdempotencyKey key) {
        return claims.values().stream()
                .filter(claim -> claim.notice().key().equals(key))
                .findFirst()
                .map(InMemoryClaimRepository::copyOf);
    }

    @Override
    public synchronized List<Claim> findByPolicy(String policyNumber) {
        return claims.values().stream()
                .filter(claim -> claim.notice().policyNumber().equals(policyNumber))
                .map(InMemoryClaimRepository::copyOf)
                .toList();
    }

    private static Claim copyOf(Claim claim) {
        return Claim.restore(claim.id(), claim.notice(), claim.status(), claim.reviewReasons());
    }
}
