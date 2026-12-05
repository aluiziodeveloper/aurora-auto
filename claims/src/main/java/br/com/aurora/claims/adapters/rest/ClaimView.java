package br.com.aurora.claims.adapters.rest;

import br.com.aurora.claims.domain.Claim;
import br.com.aurora.claims.domain.ClaimStatus;
import br.com.aurora.claims.domain.ReviewReason;
import br.com.aurora.claims.domain.VehicleCondition;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * A claim as the API shows it: the status by name, its amount when it has one, and what the insured said about the car
 * (the specialist of assistance reads it; lesson 15-04).
 */
record ClaimView(
        UUID id,
        String policyNumber,
        String plate,
        LocalDate eventDate,
        VehicleCondition vehicle,
        String status,
        @Nullable BigDecimal amount,
        Set<ReviewReason> reviewReasons) {

    static ClaimView of(Claim claim) {
        return new ClaimView(
                claim.id().value(),
                claim.notice().policyNumber(),
                claim.notice().plate(),
                claim.notice().eventDate(),
                claim.notice().vehicle(),
                claim.status().getClass().getSimpleName(),
                amountOf(claim.status()),
                claim.reviewReasons());
    }

    private static @Nullable BigDecimal amountOf(ClaimStatus status) {
        return switch (status) {
            case ClaimStatus.Reported s -> null;
            case ClaimStatus.InInspection s -> null;
            case ClaimStatus.InAdjustment s -> s.repairEstimate().amount();
            case ClaimStatus.RepairAuthorized s -> s.indemnity().amount();
            case ClaimStatus.InRepair s -> s.indemnity().amount();
            case ClaimStatus.Completed s -> s.indemnity().amount();
            case ClaimStatus.TotalLossProposed s -> s.indemnity().amount();
            case ClaimStatus.TotalLoss s -> s.indemnity().amount();
            case ClaimStatus.Indemnified s -> s.indemnity().amount();
            case ClaimStatus.Denied s -> null;
        };
    }
}
