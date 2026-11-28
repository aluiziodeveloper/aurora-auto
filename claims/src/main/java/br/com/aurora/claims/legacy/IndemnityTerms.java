package br.com.aurora.claims.legacy;

import java.math.BigDecimal;

/** What the policy says about paying a claim: the reference value of the car and the deductible, when there is one. */
public record IndemnityTerms(BigDecimal referenceValue, BigDecimal deductible) {

    private static final BigDecimal TOTAL_LOSS_SHARE = new BigDecimal("0.75");

    boolean isTotalLoss(BigDecimal repairEstimate) {
        return repairEstimate.compareTo(referenceValue.multiply(TOTAL_LOSS_SHARE)) > 0;
    }

    BigDecimal partialIndemnity(BigDecimal repairEstimate) {
        if (deductible == null) {
            return repairEstimate;
        }
        // Never below zero: an estimate under the deductible pays nothing.
        return repairEstimate.subtract(deductible).max(BigDecimal.ZERO);
    }
}
