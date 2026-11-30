package br.com.aurora.assistance.adapters.policy;

import br.com.aurora.assistance.application.PolicyCoverageLists;
import br.com.aurora.assistance.application.PolicyCoverages;
import br.com.aurora.assistance.domain.Coverage;
import br.com.aurora.assistance.domain.CoverageList;
import br.com.aurora.assistance.domain.CoverageStatus;
import br.com.aurora.policy.application.CoverageAnswer;
import br.com.aurora.policy.application.CoveragesAnswer;
import br.com.aurora.policy.application.PolicyQueries;
import java.time.LocalDate;
import java.util.List;

/** Adapter and anticorruption layer: asks the policy context and translates its answer to the assistant's words. */
public final class PolicyContextCoverages implements PolicyCoverages, PolicyCoverageLists {

    private final PolicyQueries policies;

    public PolicyContextCoverages(PolicyQueries policies) {
        this.policies = policies;
    }

    @Override
    public CoverageStatus statusOf(String policyNumber, Coverage coverage, LocalDate date) {
        CoverageAnswer answer;
        try {
            answer = policies.coverageOf(policyNumber, coverage.name(), date);
        } catch (IllegalArgumentException malformedNumber) {
            // The only refusal of coverageOf for a coverage of the enum: the number is not a policy number.
            return new CoverageStatus(policyNumber, coverage, CoverageStatus.Status.INVALID_POLICY_NUMBER, null);
        }
        CoverageStatus.Status status = switch (answer.status()) {
            case COVERED -> CoverageStatus.Status.COVERED;
            case NOT_COVERED -> CoverageStatus.Status.NOT_COVERED;
            case OUTSIDE_PERIOD -> CoverageStatus.Status.OUTSIDE_PERIOD;
            case UNKNOWN_POLICY -> CoverageStatus.Status.UNKNOWN_POLICY;
        };
        return new CoverageStatus(
                policyNumber,
                coverage,
                status,
                answer.deductible() == null ? null : answer.deductible().amount());
    }

    @Override
    public CoverageList coveragesOf(String policyNumber, LocalDate date) {
        CoveragesAnswer answer;
        try {
            answer = policies.coveragesOf(policyNumber, date);
        } catch (IllegalArgumentException malformedNumber) {
            return new CoverageList(policyNumber, CoverageList.Status.INVALID_POLICY_NUMBER, List.of());
        }
        CoverageList.Status status = switch (answer.status()) {
            case IN_FORCE -> CoverageList.Status.IN_FORCE;
            case OUTSIDE_PERIOD -> CoverageList.Status.OUTSIDE_PERIOD;
            case UNKNOWN_POLICY -> CoverageList.Status.UNKNOWN_POLICY;
        };
        return new CoverageList(
                policyNumber,
                status,
                answer.lines().stream()
                        .map(line -> new CoverageList.Line(
                                Coverage.valueOf(line.coverage()),
                                line.deductible().amount()))
                        .toList());
    }
}
