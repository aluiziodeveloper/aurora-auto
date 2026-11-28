package br.com.aurora.claims.application;

import br.com.aurora.claims.domain.Claim;
import br.com.aurora.claims.domain.ClaimId;
import java.util.Optional;

/** Port: where the claims are kept. */
public interface ClaimRepository {

    ClaimId nextId();

    void save(Claim claim);

    Optional<Claim> find(ClaimId id);
}
