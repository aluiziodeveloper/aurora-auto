package br.com.aurora.evals;

import br.com.aurora.policy.domain.CoverageType;
import java.math.BigDecimal;
import org.jspecify.annotations.Nullable;

/**
 * One question of the golden dataset and what must be true in the answer, as the domain says it.
 *
 * @param id a stable name for the case
 * @param question what the policyholder asks, with the number of the policy
 * @param policyNumber the policy asked about
 * @param coverage the coverage asked about: what checkCoverage must be called with
 * @param expected what the policy says about the coverage on the day of the dataset
 * @param deductible the deductible in reais, only when the coverage is covered
 */
public record GoldenCase(
        String id,
        String question,
        String policyNumber,
        CoverageType coverage,
        Status expected,
        @Nullable BigDecimal deductible) {

    /** The same three answers as the status of checkCoverage. */
    public enum Status {
        COVERED,
        NOT_COVERED,
        OUTSIDE_PERIOD
    }
}
