package br.com.aurora.inspection.adapters.mcp;

/** The answer of inspectionStatus: the claim it speaks of (INC-08), and where its inspection is. */
public record InspectionStatus(String claimId, Status status) {

    public enum Status {
        SCHEDULED,
        COMPLETED
    }
}
