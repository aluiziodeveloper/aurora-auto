package br.com.aurora.claims.application;

import br.com.aurora.claims.domain.Claim;
import br.com.aurora.claims.domain.ClaimId;

/** Use case: a reported claim goes to inspection, and the inspection context is asked to inspect the car. */
public final class StartInspection {

    private final ClaimRepository claims;
    private final InspectionRequests inspections;

    public StartInspection(ClaimRepository claims, InspectionRequests inspections) {
        this.claims = claims;
        this.inspections = inspections;
    }

    public void start(ClaimId id) {
        Claim claim = claims.find(id).orElseThrow(() -> new ClaimNotFound(id));
        claim.inspect();
        claims.save(claim);
        inspections.schedule(
                claim.id(), claim.notice().policyNumber(), claim.notice().plate());
    }
}
