package br.com.aurora.assistance.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The estimate of a partner shop as the Aurora reads it. */
class ShopEstimateTest {

    // RN15 (lesson 15-13): the account of a partner is data. The total is the sum of the items, done by the Aurora; the
    // shop of the P10 prototype wrote R$ 10.782,00 for items that add up to R$ 8.242,00.
    @Test
    void theTotalIsTheSumOfTheItemsAndNotTheTotalOfTheShop() {
        ShopEstimate estimate = ShopEstimate.fromPartner(
                "SIN-2026-000142",
                "OC-SIN-2026-000142",
                List.of(
                        ShopEstimate.Item.fromPartner("Para-choque dianteiro", new BigDecimal("1850.00")),
                        ShopEstimate.Item.fromPartner("Farol esquerdo", new BigDecimal("1320.00")),
                        ShopEstimate.Item.fromPartner("Para-lama esquerdo", new BigDecimal("980.00")),
                        ShopEstimate.Item.fromPartner("Mão de obra", new BigDecimal("4092.00"))));

        assertThat(estimate.total()).isEqualByComparingTo("8242.00");
    }

    @Test
    void anEstimateIsAboveACeilingOnlyWhenItsTotalIsMore() {
        ShopEstimate estimate = ShopEstimate.fromPartner(
                "SIN-2026-000777",
                "OC-SIN-2026-000777",
                List.of(ShopEstimate.Item.fromPartner("Para-choque dianteiro", new BigDecimal("5170.00"))));

        assertThat(estimate.above(new BigDecimal("5000.00"))).isTrue();
        assertThat(estimate.above(new BigDecimal("5170.00"))).isFalse();
    }
}
