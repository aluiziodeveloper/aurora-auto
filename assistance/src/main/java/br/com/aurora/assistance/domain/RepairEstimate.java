package br.com.aurora.assistance.domain;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * A repair estimate as the assistant sees it, from the claims API: the amount in reais, where it is, and who
 * authorizes it under RN02. The limit is the claims context's rule; the assistant reads the approver and does not
 * repeat it (lesson 08-10).
 */
public record RepairEstimate(UUID id, BigDecimal amount, Status status, Approver approver) {

    public enum Status {
        OPEN,
        /** Parked in the claims context for the adjuster to decide (RN02, lesson 15-09). */
        AWAITING_ADJUSTER,
        AUTHORIZED,
        SUPERSEDED
    }

    public enum Approver {
        AUTOMATIC,
        ADJUSTER
    }

    public static RepairEstimate open(UUID id, BigDecimal amount, Approver approver) {
        return new RepairEstimate(id, amount, Status.OPEN, approver);
    }

    public RepairEstimate awaitingAdjuster() {
        return new RepairEstimate(id, amount, Status.AWAITING_ADJUSTER, approver);
    }

    public RepairEstimate authorized() {
        return new RepairEstimate(id, amount, Status.AUTHORIZED, approver);
    }
}
