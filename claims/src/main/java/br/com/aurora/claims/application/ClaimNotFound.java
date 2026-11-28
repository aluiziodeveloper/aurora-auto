package br.com.aurora.claims.application;

import br.com.aurora.claims.domain.ClaimId;

/** A use case was asked about a claim that does not exist. */
public final class ClaimNotFound extends RuntimeException {

    public ClaimNotFound(ClaimId id) {
        super("Unknown claim: " + id.value());
    }
}
