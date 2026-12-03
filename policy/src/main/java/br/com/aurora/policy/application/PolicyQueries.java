package br.com.aurora.policy.application;

import br.com.aurora.policy.domain.CoverageType;
import br.com.aurora.policy.domain.LicensePlate;
import br.com.aurora.policy.domain.LossAssessment;
import br.com.aurora.policy.domain.Policy;
import br.com.aurora.policy.domain.PolicyNumber;
import br.com.aurora.shared.domain.Money;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** The questions other contexts ask about a policy. They send text and get answers; the domain types stay here. */
public final class PolicyQueries {

    private final PolicyRepository policies;
    private final VehicleValueTable table;

    public PolicyQueries(PolicyRepository policies, VehicleValueTable table) {
        this.policies = policies;
        this.table = table;
    }

    /** RN01. A malformed number or plate is refused with the message of its value object. */
    public CoverAnswer coverFor(String policyNumber, String plate, LocalDate eventDate) {
        PolicyNumber number = PolicyNumber.parse(policyNumber);
        LicensePlate vehicle = LicensePlate.parse(plate);
        Optional<Policy> found = policies.find(number);
        if (found.isEmpty()) {
            return CoverAnswer.UNKNOWN_POLICY;
        }
        Policy policy = found.get();
        if (!policy.isInForceOn(eventDate)) {
            return CoverAnswer.OUTSIDE_PERIOD;
        }
        if (!policy.insures(vehicle)) {
            return CoverAnswer.OTHER_VEHICLE;
        }
        return CoverAnswer.COVERED;
    }

    /** A coverage of the policy on a date, with its deductible. A malformed number or an unknown coverage is refused. */
    public CoverageAnswer coverageOf(String policyNumber, String coverage, LocalDate date) {
        CoverageType type = CoverageType.valueOf(coverage);
        Optional<Policy> found = policies.find(PolicyNumber.parse(policyNumber));
        if (found.isEmpty()) {
            return new CoverageAnswer(CoverageAnswer.Status.UNKNOWN_POLICY, null);
        }
        if (!found.get().isInForceOn(date)) {
            return new CoverageAnswer(CoverageAnswer.Status.OUTSIDE_PERIOD, null);
        }
        return found.get()
                .coverageFor(type, date)
                .map(c -> new CoverageAnswer(
                        CoverageAnswer.Status.COVERED, c.deductible().amount()))
                .orElse(new CoverageAnswer(CoverageAnswer.Status.NOT_COVERED, null));
    }

    /** The coverages of the policy on a date, each with its deductible. A malformed number is refused. */
    public CoveragesAnswer coveragesOf(String policyNumber, LocalDate date) {
        Optional<Policy> found = policies.find(PolicyNumber.parse(policyNumber));
        if (found.isEmpty()) {
            return new CoveragesAnswer(CoveragesAnswer.Status.UNKNOWN_POLICY, List.of());
        }
        if (!found.get().isInForceOn(date)) {
            return new CoveragesAnswer(CoveragesAnswer.Status.OUTSIDE_PERIOD, List.of());
        }
        return new CoveragesAnswer(
                CoveragesAnswer.Status.IN_FORCE,
                found.get().coveragesOn(date).stream()
                        .map(c -> new CoveragesAnswer.Line(
                                c.type().name(), c.deductible().amount()))
                        .toList());
    }

    /** The period of the policy and its coverages on a date. Empty for an unknown policy; a malformed number is refused. */
    public Optional<PolicySummary> summaryOf(String policyNumber, LocalDate date) {
        return policies.find(PolicyNumber.parse(policyNumber))
                .map(policy -> new PolicySummary(
                        policy.period().start(),
                        policy.period().end(),
                        policy.isInForceOn(date),
                        policy.coveragesOn(date).stream()
                                .map(c -> new CoveragesAnswer.Line(
                                        c.type().name(), c.deductible().amount()))
                                .toList()));
    }

    /** RN16: the first day of the coverage. The policy must exist: a claim was only reported if it did. */
    public LocalDate coverageStartOf(String policyNumber) {
        return policies.find(PolicyNumber.parse(policyNumber))
                .orElseThrow(() -> new IllegalArgumentException("Unknown policy: " + policyNumber))
                .period()
                .start();
    }

    /** RN05, RN08 and RN09, decided by the policy. The policy must exist: a claim was only reported if it did. */
    public IndemnityAnswer indemnityFor(String policyNumber, LocalDate eventDate, Money repairEstimate) {
        Policy policy = policies.find(PolicyNumber.parse(policyNumber))
                .orElseThrow(() -> new IllegalArgumentException("Unknown policy: " + policyNumber));
        Money tableValue = table.valueOf(policy.vehicle(), eventDate);
        return switch (policy.assess(tableValue, eventDate, repairEstimate)) {
            case LossAssessment.TotalLoss total -> new IndemnityAnswer(IndemnityAnswer.Loss.TOTAL, total.indemnity());
            case LossAssessment.PartialLoss partial ->
                new IndemnityAnswer(IndemnityAnswer.Loss.PARTIAL, partial.indemnity());
            case LossAssessment.NotCovered notCovered ->
                new IndemnityAnswer(IndemnityAnswer.Loss.NOT_COVERED, Money.ZERO);
        };
    }
}
