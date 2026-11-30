package br.com.aurora.assistance.domain;

import java.math.BigDecimal;
import java.util.List;

/**
 * The coverages a policy has today, each with its deductible in reais: the answer to "which coverages do I have", in one
 * call. It names the policy it speaks of; outside the period or for an unknown policy, there are no lines.
 */
public record CoverageList(String policyNumber, Status status, List<Line> coverages) {

    public CoverageList {
        coverages = List.copyOf(coverages);
    }

    public enum Status {
        IN_FORCE,
        OUTSIDE_PERIOD,
        UNKNOWN_POLICY,
        INVALID_POLICY_NUMBER
    }

    public record Line(Coverage coverage, BigDecimal deductible) {}
}
