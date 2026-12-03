package br.com.aurora.claims.adapters.mcp;

/** The answer of authorizeRepair: the estimate it speaks of (INC-08), and its status. Anything else is a problem. */
public record RepairAuthorization(String estimateId, Status status) {

    public enum Status {
        AUTHORIZED
    }
}
