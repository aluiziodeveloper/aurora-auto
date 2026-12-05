package br.com.aurora.assistance.application;

import br.com.aurora.assistance.domain.RepairAuthorization;
import br.com.aurora.assistance.domain.RepairEstimate;
import java.util.Optional;
import java.util.UUID;

/**
 * Use case: the insured asks for the authorization of a repair. RN02: the model asks, and it never approves; above the
 * limit, an adjuster confirms the call before it runs (lesson 08-10).
 */
public final class AuthorizeRepair {

    private final RepairEstimates estimates;

    public AuthorizeRepair(RepairEstimates estimates) {
        this.estimates = estimates;
    }

    public RepairAuthorization authorize(String estimateId) {
        Optional<UUID> id = parse(estimateId);
        if (id.isEmpty()) {
            return new RepairAuthorization(estimateId, RepairAuthorization.Status.INVALID_ESTIMATE_ID);
        }
        // RN02 (lesson 15-09): the adjuster authorized it in the back office; the model reads the decision as data.
        if (estimates.find(id.get()).map(RepairEstimate::status).orElse(null) == RepairEstimate.Status.AUTHORIZED) {
            return new RepairAuthorization(estimateId, RepairAuthorization.Status.AUTHORIZED);
        }
        return new RepairAuthorization(estimateId, estimates.authorize(id.get()));
    }

    /** RN02 (lesson 15-09): whether an adjuster already authorized the estimate, in the claims context. */
    public boolean adjusterAuthorized(String estimateId) {
        return parse(estimateId)
                .flatMap(estimates::find)
                .map(estimate -> estimate.status() == RepairEstimate.Status.AUTHORIZED)
                .orElse(false);
    }

    /** RN02 (lesson 15-09): the call that waits for an adjuster becomes a request the claims context keeps. */
    public void requestAdjuster(String estimateId) {
        parse(estimateId).ifPresent(estimates::awaitAdjuster);
    }

    /**
     * Whether an adjuster decides the authorization. The amount is the one the shop sent, kept by the claims context,
     * and never one the model wrote. An estimate that does not exist needs no one: the authorization only says so. One
     * the adjuster already authorized needs no one either: the decision is there (lesson 15-09).
     */
    public boolean needsAdjuster(String estimateId) {
        return parse(estimateId)
                .flatMap(estimates::find)
                .map(estimate -> estimate.approver() == RepairEstimate.Approver.ADJUSTER
                        && estimate.status() != RepairEstimate.Status.AUTHORIZED)
                .orElse(false);
    }

    private static Optional<UUID> parse(String estimateId) {
        try {
            return Optional.of(UUID.fromString(estimateId));
        } catch (IllegalArgumentException malformed) {
            return Optional.empty();
        }
    }
}
