package br.com.aurora.claims.application;

import br.com.aurora.claims.domain.ClaimId;
import br.com.aurora.claims.domain.RepairEstimate;
import br.com.aurora.claims.domain.RepairEstimateId;
import br.com.aurora.shared.domain.Money;

/** Use case: a repair shop sends the estimate of a claim. */
public final class SubmitRepairEstimate {

    private final ClaimRepository claims;
    private final RepairEstimateRepository estimates;

    public SubmitRepairEstimate(ClaimRepository claims, RepairEstimateRepository estimates) {
        this.claims = claims;
        this.estimates = estimates;
    }

    public RepairEstimateId submit(ClaimId claim, String shop, Money amount) {
        if (claims.find(claim).isEmpty()) {
            throw new ClaimNotFound(claim);
        }
        RepairEstimate estimate = RepairEstimate.submit(estimates.nextId(), claim, shop, amount);
        estimates.save(estimate);
        return estimate.id();
    }
}
