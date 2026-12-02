package br.com.aurora.claims.domain;

import br.com.aurora.claims.domain.EstimateStatus.Authorized;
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

    public void authorize() {
        if (!(status instanceof Open)) {
            // A rule of the business, answered as a conflict by the API (lesson 08-10).
            throw new ClaimStepRefused("Only an open estimate can be authorized");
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
