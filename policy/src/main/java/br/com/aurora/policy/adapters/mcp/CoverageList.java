package br.com.aurora.policy.adapters.mcp;

import java.math.BigDecimal;
import java.util.List;

/** The answer of listCoverages: every coverage of the policy today, each with its deductible in reais. */
public record CoverageList(String policyNumber, Status status, List<Line> coverages) {

    public CoverageList {
        coverages = List.copyOf(coverages);
    }

    public enum Status {
        IN_FORCE,
        OUTSIDE_PERIOD
    }

    public record Line(AskedCoverage coverage, BigDecimal deductible) {}
}
