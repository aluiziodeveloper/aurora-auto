package br.com.aurora.claims.application;

import br.com.aurora.claims.domain.Claim;
import br.com.aurora.claims.domain.ClaimId;
import br.com.aurora.claims.domain.IdempotencyKey;
import java.util.List;
import java.util.Optional;

/** Port: where the claims are kept. */
public interface ClaimRepository {

    ClaimId nextId();

    /**
     * Saves the claim as it is now; a change to a claim is kept only when it is saved. RN10: a second claim with the
     * idempotency key of another claim is refused with {@link DuplicateIdempotencyKey}, even if both arrive together.
     */
    void save(Claim claim);

    Optional<Claim> find(ClaimId id);

    /** RN10: the claim that an earlier attempt with this key reported, if any. */
    Optional<Claim> findByIdempotencyKey(IdempotencyKey key);

    /** RN16: the claims of a policy, to count the repeated ones. */
    List<Claim> findByPolicy(String policyNumber);
}
