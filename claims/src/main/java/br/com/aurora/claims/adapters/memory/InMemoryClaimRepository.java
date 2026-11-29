package br.com.aurora.claims.adapters.memory;

import br.com.aurora.claims.application.ClaimRepository;
import br.com.aurora.claims.domain.Claim;
import br.com.aurora.claims.domain.ClaimId;
import br.com.aurora.claims.domain.IdempotencyKey;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Adapter: the claims in memory. The use case tests use it as their fake. */
public final class InMemoryClaimRepository implements ClaimRepository {

    private final Map<ClaimId, Claim> claims = new ConcurrentHashMap<>();

    @Override
    public ClaimId nextId() {
        return new ClaimId(UUID.randomUUID());
    }

    @Override
    public void save(Claim claim) {
        claims.put(claim.id(), claim);
    }

    @Override
    public Optional<Claim> find(ClaimId id) {
        return Optional.ofNullable(claims.get(id));
    }

    @Override
    public Optional<Claim> findByIdempotencyKey(IdempotencyKey key) {
        return claims.values().stream()
                .filter(claim -> claim.notice().key().equals(key))
                .findFirst();
    }

    @Override
    public List<Claim> findByPolicy(String policyNumber) {
        return claims.values().stream()
                .filter(claim -> claim.notice().policyNumber().equals(policyNumber))
                .toList();
    }
}
