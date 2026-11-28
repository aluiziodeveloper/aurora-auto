package br.com.aurora.policy.domain;

import br.com.aurora.shared.domain.Money;
import java.math.BigDecimal;

/**
 * RN08: the car is a total loss when the repair estimate reaches 75% of its reference value. Reaches: exactly 75% is
 * already a total loss. The share is a clause of Aurora's general conditions, like the deductible.
 */
public record TotalLossPolicy(BigDecimal share) {

    /** The 75% of Aurora's general conditions. */
    public static final TotalLossPolicy GENERAL_CONDITIONS = new TotalLossPolicy(new BigDecimal("0.75"));

    public TotalLossPolicy {
        if (share.signum() <= 0 || share.compareTo(BigDecimal.ONE) > 0) {
            throw new IllegalArgumentException("The total loss share must be above 0 and at most 1: " + share);
        }
    }

    /** Compared without rounding: the limit of a reference value with cents may fall between two cents. */
    public boolean isTotalLoss(Money repairEstimate, ReferenceValue referenceValue) {
        BigDecimal limit = referenceValue.amount().amount().multiply(share);
        return repairEstimate.amount().compareTo(limit) >= 0;
    }
}
