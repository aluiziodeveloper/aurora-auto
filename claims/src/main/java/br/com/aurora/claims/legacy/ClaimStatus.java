package br.com.aurora.claims.legacy;

/** Where a claim stands. The legacy kept it as free text; the names are the same, so nothing stored changes. */
public enum ClaimStatus {
    REPORTED,
    IN_INSPECTION,
    IN_ADJUSTMENT,
    REPAIR_AUTHORIZED,
    IN_REPAIR,
    COMPLETED,
    TOTAL_LOSS,
    INDEMNIFIED,
    DENIED
}
