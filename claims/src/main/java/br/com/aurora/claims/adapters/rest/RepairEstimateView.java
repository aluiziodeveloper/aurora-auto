package br.com.aurora.claims.adapters.rest;

import br.com.aurora.claims.domain.ApprovalLimit;
import br.com.aurora.claims.domain.RepairEstimate;
import java.math.BigDecimal;
import java.util.UUID;

/**
 * A repair estimate as the API shows it: the status by name, and who authorizes it under RN02. The client reads the
 * approver and does not repeat the limit (lesson 08-10).
 */
record RepairEstimateView(UUID id, UUID claim, String shop, BigDecimal amount, String status, String approver) {

    static RepairEstimateView of(RepairEstimate estimate) {
        return new RepairEstimateView(
                estimate.id().value(),
                estimate.claim().value(),
                estimate.shop(),
                estimate.amount().amount(),
                estimate.status().getClass().getSimpleName(),
                ApprovalLimit.AURORA.approverOf(estimate.amount()).name());
    }
}
