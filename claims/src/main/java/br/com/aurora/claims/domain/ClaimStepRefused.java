package br.com.aurora.claims.domain;

/**
 * The state machine refused a step: the claim is not in a status that allows it. It is a rule of the business, not a
 * bug, so it gets its own type: an edge can answer it without answering every {@link IllegalStateException} the same.
 */
public final class ClaimStepRefused extends IllegalStateException {

    public ClaimStepRefused(String message) {
        super(message);
    }
}
