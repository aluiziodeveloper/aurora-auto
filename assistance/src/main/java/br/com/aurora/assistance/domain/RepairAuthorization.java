package br.com.aurora.assistance.domain;

/** What happened to a request to authorize a repair. It names the estimate it speaks of (INC-08). */
public record RepairAuthorization(String estimateId, Status status) {

    public enum Status {
        AUTHORIZED,
        NOT_OPEN,
        UNKNOWN_ESTIMATE,
        INVALID_ESTIMATE_ID
    }
}
