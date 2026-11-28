package br.com.aurora.policy.application;

import br.com.aurora.policy.domain.LicensePlate;
import br.com.aurora.policy.domain.Policy;
import br.com.aurora.policy.domain.PolicyNumber;
import java.time.LocalDate;
import java.util.Optional;

/** The questions other contexts ask about a policy. They send text and get answers; the domain types stay here. */
public final class PolicyQueries {

    private final PolicyRepository policies;

    public PolicyQueries(PolicyRepository policies) {
        this.policies = policies;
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
}
