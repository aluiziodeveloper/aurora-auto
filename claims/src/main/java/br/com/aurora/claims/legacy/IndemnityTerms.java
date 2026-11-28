package br.com.aurora.claims.legacy;

import br.com.aurora.policy.domain.ReferenceValue;
import br.com.aurora.policy.domain.TotalLossPolicy;
import br.com.aurora.shared.domain.Money;
import java.math.BigDecimal;

/** What the policy says about paying a claim: the reference value of the car and the deductible, when there is one. */
public record IndemnityTerms(BigDecimal referenceValue, BigDecimal deductible) {

    /** RN08 now lives in the policy context; the legacy {@code >} became the {@code >=} of the rule. */
    boolean isTotalLoss(BigDecimal repairEstimate) {
        return TotalLossPolicy.GENERAL_CONDITIONS.isTotalLoss(
                new Money(repairEstimate), new ReferenceValue(new Money(referenceValue)));
    }

    BigDecimal partialIndemnity(BigDecimal repairEstimate) {
        if (deductible == null) {
            return repairEstimate;
        }
        // Never below zero: an estimate under the deductible pays nothing.
        return repairEstimate.subtract(deductible).max(BigDecimal.ZERO);
    }
}
