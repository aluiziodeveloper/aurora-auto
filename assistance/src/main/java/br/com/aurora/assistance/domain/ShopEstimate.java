package br.com.aurora.assistance.domain;

import java.math.BigDecimal;
import java.util.List;

/**
 * The estimate of a partner shop as the Aurora reads it: the reference of the shop, the items with their amounts, and
 * the total the shop informs. Nothing else the shop sends reaches the assistant (RN15, lesson 12-03).
 */
public record ShopEstimate(String shopReference, List<Item> items, BigDecimal total) {

    public record Item(String description, BigDecimal amount) {}

    public ShopEstimate {
        items = List.copyOf(items);
    }
}
