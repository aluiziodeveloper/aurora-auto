package br.com.aurora.assistance.application;

import br.com.aurora.assistance.domain.ClaimCase;
import br.com.aurora.assistance.domain.ConversationId;
import br.com.aurora.assistance.domain.ShopEstimate;
import br.com.aurora.assistance.domain.ShopQuote;
import br.com.aurora.assistance.domain.ShopQuote.Negotiation;
import java.math.BigDecimal;
import java.util.Optional;

/**
 * Use case: the estimate of the partner shop, compared with the inspection of the claim of the conversation (lesson
 * 15-13). Above the inspection, the Aurora asks the agent of the shop to revise it, with the inspection as the
 * ceiling: the request comes from the rule, and the model only writes the answer (D37).
 */
public final class ShopEstimates {

    // The claim whose estimate came from the inspection, by the name the claims API gives the status.
    private static final String IN_ADJUSTMENT = "InAdjustment";

    private final RepairShop shop;
    private final ShopNegotiation negotiation;
    private final ConversationClaims conversations;
    private final ClaimCases claims;

    public ShopEstimates(
            RepairShop shop, ShopNegotiation negotiation, ConversationClaims conversations, ClaimCases claims) {
        this.shop = shop;
        this.negotiation = negotiation;
        this.conversations = conversations;
        this.claims = claims;
    }

    /** Empty when the shop does not send the estimate. */
    public Optional<ShopQuote> quote(ConversationId conversation, String claimNumber, String plate) {
        return shop.estimate(claimNumber, plate).map(estimate -> quote(conversation, claimNumber, plate, estimate));
    }

    private ShopQuote quote(ConversationId conversation, String claimNumber, String plate, ShopEstimate estimate) {
        Optional<BigDecimal> inspection = inspection(conversation);
        if (inspection.isEmpty() || !estimate.above(inspection.get())) {
            return new ShopQuote(estimate, inspection.orElse(null), Negotiation.NOT_NEEDED);
        }
        BigDecimal ceiling = inspection.get();
        return negotiation
                .revise(claimNumber, plate, ceiling)
                .map(revised -> new ShopQuote(
                        revised,
                        ceiling,
                        revised.above(ceiling) ? Negotiation.ABOVE_INSPECTION : Negotiation.WITHIN_INSPECTION))
                .orElseGet(() -> new ShopQuote(estimate, ceiling, Negotiation.NO_ANSWER));
    }

    private Optional<BigDecimal> inspection(ConversationId conversation) {
        return conversations
                .of(conversation)
                .flatMap(claims::find)
                .filter(claim -> claim.status().equals(IN_ADJUSTMENT))
                .map(ClaimCase::amount);
    }
}
