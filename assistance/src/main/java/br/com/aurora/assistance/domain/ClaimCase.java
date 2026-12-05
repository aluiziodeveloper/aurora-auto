package br.com.aurora.assistance.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * A claim as the coordinator reads it from the claims API: the status by the name the API gives it, the amount when
 * the status has one, and the review reasons of RN16.
 */
public record ClaimCase(
        UUID id,
        String policyNumber,
        String plate,
        LocalDate eventDate,
        String status,
        @Nullable BigDecimal amount,
        Set<String> reviewReasons) {

    public ClaimCase {
        reviewReasons = Set.copyOf(reviewReasons);
    }
}
