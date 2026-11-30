package br.com.aurora.policy.application;

import br.com.aurora.shared.domain.Money;
import java.util.List;

/** The coverages a policy has on a date, each with its deductible: in the words of the policy context. */
public record CoveragesAnswer(Status status, List<Line> lines) {

    public CoveragesAnswer {
        lines = List.copyOf(lines);
    }

    public enum Status {
        IN_FORCE,
        OUTSIDE_PERIOD,
        UNKNOWN_POLICY
    }

    public record Line(String coverage, Money deductible) {}
}
