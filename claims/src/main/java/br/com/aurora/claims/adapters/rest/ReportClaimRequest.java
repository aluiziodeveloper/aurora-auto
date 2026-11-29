package br.com.aurora.claims.adapters.rest;

import br.com.aurora.claims.application.ReportClaimCommand;
import br.com.aurora.claims.domain.IdempotencyKey;
import br.com.aurora.claims.domain.VehicleCondition;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/** The body of a notice. Every field may be missing in the JSON; the conversion says which one is. */
record ReportClaimRequest(
        @Nullable String policyNumber,
        @Nullable String plate,
        @Nullable LocalDate eventDate,
        @Nullable VehicleCondition vehicle) {

    ReportClaimCommand toCommand(String idempotencyKey) {
        return new ReportClaimCommand(
                new IdempotencyKey(idempotencyKey),
                required(policyNumber, "policyNumber"),
                required(plate, "plate"),
                required(eventDate, "eventDate"),
                required(vehicle, "vehicle"));
    }

    static <T> T required(@Nullable T value, String field) {
        if (value == null) {
            throw new IllegalArgumentException("The field " + field + " is required");
        }
        return value;
    }
}
