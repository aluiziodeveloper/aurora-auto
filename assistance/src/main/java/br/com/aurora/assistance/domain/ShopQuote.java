package br.com.aurora.assistance.domain;

import java.math.BigDecimal;
import org.jspecify.annotations.Nullable;

/**
 * The estimate of a partner shop after the Aurora compared it with the inspection (lesson 15-13): the estimate the shop
 * stands by, the estimate of the inspection when the claim is in adjustment, and what the negotiation gave.
 */
public record ShopQuote(ShopEstimate estimate, @Nullable BigDecimal inspection, Negotiation negotiation) {

    public enum Negotiation {
        // Within the inspection, or with no inspection to compare: nothing to ask.
        NOT_NEEDED,
        // The shop revised the estimate down to the inspection.
        WITHIN_INSPECTION,
        // The best offer of the shop is still above the inspection: the adjuster decides (RN02).
        ABOVE_INSPECTION,
        // The shop refused the revision or did not answer in time: the estimate it sent stands.
        NO_ANSWER
    }
}
