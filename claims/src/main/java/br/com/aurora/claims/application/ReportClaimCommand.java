package br.com.aurora.claims.application;

import br.com.aurora.claims.domain.IdempotencyKey;
import br.com.aurora.claims.domain.VehicleCondition;
import java.time.LocalDate;

/**
 * What the insured sends to report a claim, with the key of the attempt (RN10). The date of the notice is not here: it
 * is the day the use case runs.
 */
public record ReportClaimCommand(
        IdempotencyKey key, String policyNumber, String plate, LocalDate eventDate, VehicleCondition vehicle) {}
