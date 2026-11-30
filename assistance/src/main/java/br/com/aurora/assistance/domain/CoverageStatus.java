package br.com.aurora.assistance.domain;

import java.math.BigDecimal;
import org.jspecify.annotations.Nullable;

/**
 * What the policy says about one coverage, today. It names the policy and the coverage it speaks of: five answers in a
 * row, each one only true or false, made the model mix them up (INC-08). The deductible is in reais, when covered.
 */
public record CoverageStatus(
        String policyNumber,
        Coverage coverage,
        Status status,
        @Nullable BigDecimal deductible) {

    public enum Status {
        COVERED,
        NOT_COVERED,
        OUTSIDE_PERIOD,
        UNKNOWN_POLICY,
        INVALID_POLICY_NUMBER
    }
}
