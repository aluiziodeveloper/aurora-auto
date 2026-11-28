package br.com.aurora.claims.domain;

/**
 * RN10: the key the client creates before the first attempt of a notice and repeats in every attempt of the same
 * notice. A UUID fits; the domain only asks for 1 to 64 characters with no blanks around them.
 */
public record IdempotencyKey(String value) {

    public IdempotencyKey {
        if (value.isBlank() || value.length() > 64 || !value.strip().equals(value)) {
            throw new IllegalArgumentException("An idempotency key has 1 to 64 characters and no blanks around them");
        }
    }
}
