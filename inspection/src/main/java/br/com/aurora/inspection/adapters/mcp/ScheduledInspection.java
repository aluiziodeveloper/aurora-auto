package br.com.aurora.inspection.adapters.mcp;

/** The answer of scheduleInspection: the claim it speaks of (INC-08), its inspection, and the status. */
public record ScheduledInspection(String claimId, String inspectionId, Status status) {

    public enum Status {
        SCHEDULED
    }
}
