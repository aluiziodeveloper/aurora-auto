package br.com.aurora.policy.adapters.mcp;

import java.math.BigDecimal;
import org.jspecify.annotations.Nullable;

/** The answer of checkCoverage: the coverage asked, its status today and, if covered, the deductible in reais. */
public record CoverageStatus(
        String policyNumber,
        AskedCoverage coverage,
        Status status,
        @Nullable BigDecimal deductible) {

    public enum Status {
        COVERED,
        NOT_COVERED,
        OUTSIDE_PERIOD
    }
}
