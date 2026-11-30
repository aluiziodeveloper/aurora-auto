package br.com.aurora.policy.application;

import br.com.aurora.shared.domain.Money;
import org.jspecify.annotations.Nullable;

/** Does a policy have a coverage on a date, and with which deductible: in the words of the policy context. */
public record CoverageAnswer(Status status, @Nullable Money deductible) {

    public enum Status {
        COVERED,
        NOT_COVERED,
        OUTSIDE_PERIOD,
        UNKNOWN_POLICY
    }
}
