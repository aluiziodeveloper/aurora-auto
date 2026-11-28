package br.com.aurora.claims.domain;

import java.time.LocalDate;

/**
 * What the insured tells when reporting a claim. The policy number and the plate stay as text here: they belong to the
 * policy context, which checks them when it answers the cover question. The key identifies the attempts of one notice
 * (RN10).
 */
public record ClaimNotice(
        IdempotencyKey key,
        String policyNumber,
        String plate,
        LocalDate eventDate,
        VehicleCondition vehicle,
        LocalDate reportedOn) {

    public ClaimNotice {
        if (reportedOn.isBefore(eventDate)) {
            throw new IllegalArgumentException(
                    "A claim cannot be reported before the event: " + reportedOn + " < " + eventDate);
        }
    }

    /** RN10: another attempt of this notice says the same. The day of the attempt may change; the request may not. */
    public boolean sameRequestAs(ClaimNotice other) {
        return key.equals(other.key)
                && policyNumber.equals(other.policyNumber)
                && plate.equals(other.plate)
                && eventDate.equals(other.eventDate)
                && vehicle == other.vehicle;
    }
}
