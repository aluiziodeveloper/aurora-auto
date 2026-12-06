package br.com.aurora.assistance.application;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.assistance.domain.ClaimCase;
import br.com.aurora.assistance.domain.ConversationId;
import br.com.aurora.assistance.domain.ShopEstimate;
import br.com.aurora.assistance.domain.ShopQuote;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

/**
 * The estimate of the shop, and the revision the Aurora asks for when it is above the inspection (lesson 15-13). The
 * request comes from the rule, never from the model: the ceiling is the estimate of the inspection of the claim.
 */
class ShopEstimatesTest {

    static final UUID CLAIM = UUID.fromString("7f3c2a10-9d4e-4b8a-a1f2-3c5d6e7f8a90");

    final Map<ConversationId, UUID> reported = new HashMap<>();
    final Map<UUID, ClaimCase> claims = new HashMap<>();
    final List<BigDecimal> ceilings = new ArrayList<>();

    @Nullable
    ShopEstimate revision;

    final ShopEstimates estimates = new ShopEstimates(
            (claimNumber, plate) -> Optional.of(estimate("5170.00")),
            (claimNumber, plate, ceiling) -> {
                ceilings.add(ceiling);
                return Optional.ofNullable(revision);
            },
            new ConversationClaims() {
                @Override
                public void reported(ConversationId conversation, UUID claim) {
                    reported.put(conversation, claim);
                }

                @Override
                public Optional<UUID> of(ConversationId conversation) {
                    return Optional.ofNullable(reported.get(conversation));
                }
            },
            id -> Optional.ofNullable(claims.get(id)));

    final ConversationId conversation = ConversationId.newOne();

    @Test
    void anEstimateWithinTheInspectionIsNotNegotiated() {
        inAdjustment("5500.00");

        ShopQuote quote =
                estimates.quote(conversation, "SIN-2026-000777", "BRA2E19").orElseThrow();

        assertThat(quote.negotiation()).isEqualTo(ShopQuote.Negotiation.NOT_NEEDED);
        assertThat(quote.estimate().total()).isEqualByComparingTo("5170.00");
        assertThat(ceilings).isEmpty();
    }

    @Test
    void anEstimateAboveTheInspectionIsRevisedWithTheInspectionAsTheCeiling() {
        inAdjustment("5000.00");
        revision = estimate("5000.00");

        ShopQuote quote =
                estimates.quote(conversation, "SIN-2026-000777", "BRA2E19").orElseThrow();

        assertThat(ceilings).containsExactly(new BigDecimal("5000.00"));
        assertThat(quote.negotiation()).isEqualTo(ShopQuote.Negotiation.WITHIN_INSPECTION);
        assertThat(quote.estimate().total()).isEqualByComparingTo("5000.00");
        assertThat(quote.inspection()).isEqualByComparingTo("5000.00");
    }

    // What the shop does not give goes to the adjuster as data: the revised estimate, and the inspection beside it.
    @Test
    void aRevisionStillAboveTheInspectionSaysSo() {
        inAdjustment("4500.00");
        revision = estimate("4810.00");

        ShopQuote quote =
                estimates.quote(conversation, "SIN-2026-000777", "BRA2E19").orElseThrow();

        assertThat(quote.negotiation()).isEqualTo(ShopQuote.Negotiation.ABOVE_INSPECTION);
        assertThat(quote.estimate().total()).isEqualByComparingTo("4810.00");
    }

    @Test
    void aShopThatDoesNotAnswerTheRevisionLeavesTheEstimateItSent() {
        inAdjustment("4500.00");

        ShopQuote quote =
                estimates.quote(conversation, "SIN-2026-000777", "BRA2E19").orElseThrow();

        assertThat(quote.negotiation()).isEqualTo(ShopQuote.Negotiation.NO_ANSWER);
        assertThat(quote.estimate().total()).isEqualByComparingTo("5170.00");
    }

    // With no claim of the conversation in adjustment there is no inspection to compare: nothing is negotiated.
    @Test
    void withNoClaimInAdjustmentNothingIsNegotiated() {
        ShopQuote noClaim =
                estimates.quote(conversation, "SIN-2026-000777", "BRA2E19").orElseThrow();
        reported.put(conversation, CLAIM);
        claims.put(CLAIM, claim("InInspection", null));
        ShopQuote inInspection =
                estimates.quote(conversation, "SIN-2026-000777", "BRA2E19").orElseThrow();

        assertThat(noClaim.negotiation()).isEqualTo(ShopQuote.Negotiation.NOT_NEEDED);
        assertThat(inInspection.negotiation()).isEqualTo(ShopQuote.Negotiation.NOT_NEEDED);
        assertThat(inInspection.inspection()).isNull();
        assertThat(ceilings).isEmpty();
    }

    private void inAdjustment(String inspection) {
        reported.put(conversation, CLAIM);
        claims.put(CLAIM, claim("InAdjustment", new BigDecimal(inspection)));
    }

    private static ClaimCase claim(String status, @Nullable BigDecimal amount) {
        return new ClaimCase(
                CLAIM, "AUR-2026-000123", "BRA2E19", LocalDate.of(2026, 11, 2), "DRIVABLE", status, amount, Set.of());
    }

    private static ShopEstimate estimate(String total) {
        return ShopEstimate.fromPartner(
                "SIN-2026-000777",
                "OC-SIN-2026-000777",
                List.of(ShopEstimate.Item.fromPartner("Para-choque dianteiro", new BigDecimal(total))));
    }
}
