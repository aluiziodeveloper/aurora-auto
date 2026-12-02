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
        RepairAuthorization.Status status =
                id.isEmpty() ? RepairAuthorization.Status.INVALID_ESTIMATE_ID : estimates.authorize(id.get());
        return new RepairAuthorization(estimateId, status);
    }

    /**
     * Whether an adjuster decides the authorization. The amount is the one the shop sent, kept by the claims context,
     * and never one the model wrote. An estimate that does not exist needs no one: the authorization only says so.
     */
    public boolean needsAdjuster(String estimateId) {
        return parse(estimateId)
                .flatMap(estimates::find)
                .map(estimate -> estimate.approver() == RepairEstimate.Approver.ADJUSTER)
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
