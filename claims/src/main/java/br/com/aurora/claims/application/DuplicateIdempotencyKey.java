package br.com.aurora.claims.application;

import br.com.aurora.claims.domain.IdempotencyKey;

/** RN10: the repository refused a second claim with a key that another claim already has. */
public final class DuplicateIdempotencyKey extends RuntimeException {

    public DuplicateIdempotencyKey(IdempotencyKey key) {
        super("Another claim already has the idempotency key " + key.value());
    }
}
