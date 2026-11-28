package br.com.aurora.claims.application;

import br.com.aurora.claims.domain.IdempotencyKey;

/** RN10: a client sent a key it had already used, with a different notice. The use case refuses instead of guessing. */
public final class IdempotencyKeyReused extends RuntimeException {

    public IdempotencyKeyReused(IdempotencyKey key) {
        super("The idempotency key " + key.value() + " was used for another notice");
    }
}
