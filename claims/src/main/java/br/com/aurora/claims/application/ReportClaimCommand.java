package br.com.aurora.claims.application;

import java.time.LocalDate;

/** What the insured sends to report a claim. The date of the notice is not here: it is the day the use case runs. */
public record ReportClaimCommand(String policyNumber, String plate, LocalDate eventDate) {}
