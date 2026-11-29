package br.com.aurora.claims.application;

import br.com.aurora.claims.domain.RepairEstimateId;

/** A use case was asked about a repair estimate that does not exist. */
public final class RepairEstimateNotFound extends RuntimeException {

    public RepairEstimateNotFound(RepairEstimateId id) {
        super("Unknown repair estimate: " + id.value());
    }
}
