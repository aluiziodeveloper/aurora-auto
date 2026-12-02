package br.com.aurora.claims.domain;

import br.com.aurora.shared.domain.Money;

/**
 * RN02: who authorizes a repair estimate. Up to the automatic limit, the Aurora's R$ 5,000 (D28), no person needs to;
 * above it, an adjuster decides. The assistant never approves: it asks, and this rule says who answers.
 */
public record ApprovalLimit(Money automatic) {

    public static final ApprovalLimit AURORA = new ApprovalLimit(Money.of("5000.00"));

    public enum Approver {
        AUTOMATIC,
        ADJUSTER
    }

    public Approver approverOf(Money amount) {
        return automatic.isLessThan(amount) ? Approver.ADJUSTER : Approver.AUTOMATIC;
    }
}
