package br.com.aurora.knowledge.domain;

import org.jspecify.annotations.Nullable;

/**
 * Who asks the index (RN03): someone not identified, or the policyholder of one policy. It comes from who is
 * authenticated, never from the question or from what the model wrote.
 */
public record Reader(@Nullable String policyNumber) {

    public Reader {
        if (policyNumber != null && policyNumber.isBlank()) {
            throw new IllegalArgumentException("a policyholder has a policy number");
        }
    }

    public static Reader anonymous() {
        return new Reader(null);
    }

    public static Reader policyholder(String policyNumber) {
        return new Reader(policyNumber);
    }
}
