package br.com.aurora.claims.application;

import br.com.aurora.claims.domain.ClaimId;

/** Port: asks the inspection context to inspect the car of a claim. */
public interface InspectionRequests {

    void schedule(ClaimId claim, String policyNumber, String plate);
}
