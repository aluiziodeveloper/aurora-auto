package br.com.aurora.claims.domain;

import java.time.LocalDate;

/**
 * What the insured tells when reporting a claim. The policy number and the plate stay as text here: they belong to the
 * policy context, which checks them when it answers the cover question.
 */
public record ClaimNotice(String policyNumber, String plate, LocalDate eventDate, LocalDate reportedOn) {

    public ClaimNotice {
        if (reportedOn.isBefore(eventDate)) {
            throw new IllegalArgumentException(
                    "A claim cannot be reported before the event: " + reportedOn + " < " + eventDate);
        }
    }
}
