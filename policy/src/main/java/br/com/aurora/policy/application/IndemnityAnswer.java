package br.com.aurora.policy.application;

import br.com.aurora.shared.domain.Money;

/** What the policy pays for a repair estimate, in the words of the policy context, for whoever asks. */
public record IndemnityAnswer(Loss loss, Money indemnity) {

    public enum Loss {
        TOTAL,
        PARTIAL,
        NOT_COVERED
    }
}
