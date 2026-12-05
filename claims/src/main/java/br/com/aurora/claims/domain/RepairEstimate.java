package br.com.aurora.claims.domain;

import br.com.aurora.claims.domain.EstimateStatus.Authorized;
import br.com.aurora.claims.domain.EstimateStatus.AwaitingAdjuster;
import br.com.aurora.claims.domain.EstimateStatus.Open;
import br.com.aurora.claims.domain.EstimateStatus.Superseded;
import br.com.aurora.shared.domain.Money;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * The estimate a repair shop sends for a claim. For the shop it is a document it writes and corrects; for Aurora it is
 * a proposal that goes through the adjustment, and an authorized estimate does not change (RN11).
 */
public final class RepairEstimate {

    private final RepairEstimateId id;
    private final ClaimId claim;
    private final String shop;
    private final @Nullable RepairEstimateId replaces;
    private Money amount;
    private EstimateStatus status = new Open();
    private final List<ClaimEvent> events = new ArrayList<>();

    private RepairEstimate(
            RepairEstimateId id, ClaimId claim, String shop, Money amount, @Nullable RepairEstimateId replaces) {
        this.id = id;
        this.claim = claim;
        this.shop = shop;
        this.amount = amount;
        this.replaces = replaces;
    }

    public static RepairEstimate submit(RepairEstimateId id, ClaimId claim, String shop, Money amount) {
        return new RepairEstimate(id, claim, shop, amount, null);
    }

    /** An estimate as a repository saved it, with no event to publish (lesson 15-09). Only repositories call it. */
    public static RepairEstimate restore(
            RepairEstimateId id,
            ClaimId claim,
            String shop,
            Money amount,
            @Nullable RepairEstimateId replaces,
            EstimateStatus status) {
        RepairEstimate estimate = new RepairEstimate(id, claim, shop, amount, replaces);
        estimate.status = status;
        return estimate;
    }

    /**
     * RN11: before the authorization, the shop changes this estimate. After it, the authorized estimate stays as it was
     * and is superseded; the change is a new open estimate, which goes back to the adjustment. The estimate that is
     * open after the change is returned.
     */
    public RepairEstimate revise(RepairEstimateId nextId, Money newAmount) {
        return switch (status) {
            case Open open -> {
                this.amount = newAmount;
                yield this;
            }
            // The adjuster decides on this amount: a change under the decision would authorize another one.
            case AwaitingAdjuster awaiting ->
                throw new ClaimStepRefused("This estimate waits for the adjuster; it changes after the decision");
            case Authorized authorized -> {
                this.status = new Superseded(nextId);
                events.add(new ClaimEvent.EstimateReplaced(id, nextId));
                yield new RepairEstimate(nextId, claim, shop, newAmount, id);
            }
            case Superseded superseded ->
                throw new IllegalStateException("This estimate was superseded; revise the estimate "
                        + superseded.by().value());
        };
    }

    /**
     * RN02 (lesson 15-09): above the limit, the request for the adjuster parks the estimate until the decision. The same
     * request twice is one: the assistant may ask again after a restart, or in another turn.
     */
    public void awaitAdjuster() {
        switch (status) {
            case Open open -> this.status = new AwaitingAdjuster();
            case AwaitingAdjuster awaiting -> {}
            case Authorized authorized -> throw new ClaimStepRefused("Only an open estimate can wait for the adjuster");
            case Superseded superseded -> throw new ClaimStepRefused("Only an open estimate can wait for the adjuster");
        }
    }

    /** Up to the limit, the open estimate; above it, the one that waits for the adjuster, by the adjuster. Once. */
    public void authorize() {
        if (!(status instanceof Open || status instanceof AwaitingAdjuster)) {
            // A rule of the business, answered as a conflict by the API (lesson 08-10).
            throw new ClaimStepRefused("Only an open estimate, or one that waits for the adjuster, can be authorized");
        }
        this.status = new Authorized();
    }

    public RepairEstimateId id() {
        return id;
    }

    public ClaimId claim() {
        return claim;
    }

    public String shop() {
        return shop;
    }

    public Money amount() {
        return amount;
    }

    public EstimateStatus status() {
        return status;
    }

    /** The estimate that counts for its claim: one that no other estimate superseded. */
    public boolean isCurrent() {
        return !(status instanceof Superseded);
    }

    public Optional<RepairEstimateId> replaces() {
        return Optional.ofNullable(replaces);
    }

    /** What happened since the last pull, for the use case to publish. */
    public List<ClaimEvent> pullEvents() {
        List<ClaimEvent> pulled = List.copyOf(events);
        events.clear();
        return pulled;
    }

    @Override
    public boolean equals(@Nullable Object other) {
        return other instanceof RepairEstimate estimate && id.equals(estimate.id);
    }

    @Override
    public int hashCode() {
        return id.hashCode();
    }
}
