package br.com.aurora.claims.application;

import br.com.aurora.claims.domain.Claim;
import br.com.aurora.claims.domain.ClaimId;
import br.com.aurora.claims.domain.IdempotencyKey;
import java.util.Optional;

/** Port: where the claims are kept. */
public interface ClaimRepository {

    ClaimId nextId();

    void save(Claim claim);

    Optional<Claim> find(ClaimId id);

    /** RN10: the claim that an earlier attempt with this key reported, if any. */
    Optional<Claim> findByIdempotencyKey(IdempotencyKey key);
}
