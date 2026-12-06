package br.com.aurora.assistance.domain;

import java.math.BigDecimal;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The estimate of a partner shop as the Aurora reads it: the reference of the shop, the items with their amounts, and
 * the total, which the Aurora adds up from the items. Nothing else the shop sends reaches the assistant (RN15, lesson
 * 12-03), what it does send reaches it only in a shape the Aurora knows (lesson 14-07), and the account of the shop is
 * never taken (lesson 15-13).
 */
public record ShopEstimate(@Nullable String shopReference, List<Item> items, BigDecimal total) {

    /** An item of the estimate. A held item has the amount of the shop and the words of the Aurora. */
    public record Item(String description, BigDecimal amount, boolean held) {

        public static Item fromPartner(String description, BigDecimal amount) {
            return PartnerText.itemDescription(description)
                    .map(name -> new Item(name, amount, false))
                    .orElseGet(() -> new Item(PartnerText.HELD, amount, true));
        }
    }

    public ShopEstimate {
        items = List.copyOf(items);
    }

    /**
     * The estimate of a shop for a claim the Aurora asked about: the reference only if it is of that claim, and the
     * total of the items, whatever total the shop wrote.
     */
    public static ShopEstimate fromPartner(String claimNumber, String reference, List<Item> items) {
        BigDecimal total = items.stream().map(Item::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new ShopEstimate(PartnerText.reference(reference, claimNumber).orElse(null), items, total);
    }

    public boolean above(BigDecimal ceiling) {
        return total.compareTo(ceiling) > 0;
    }
}
