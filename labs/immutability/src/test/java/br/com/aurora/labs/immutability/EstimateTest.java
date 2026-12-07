package br.com.aurora.labs.immutability;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class EstimateTest {

    private static final Item BUMPER = new Item("bumper", new BigDecimal("1200.00"));
    private static final Item HEADLIGHT = new Item("headlight", new BigDecimal("850.50"));

    @Test
    void theTotalIsTheSumOfTheItems() {
        Estimate estimate = new Estimate(List.of(BUMPER, HEADLIGHT));

        assertThat(estimate.total()).isEqualByComparingTo("2050.50");
    }

    @Test
    void theItemsKeepTheirOrder() {
        Estimate estimate = new Estimate(List.of(HEADLIGHT, BUMPER));

        assertThat(estimate.items()).containsExactly(HEADLIGHT, BUMPER);
    }

    @Test
    void aChangeToTheListItCameFromDoesNotChangeTheEstimate() {
        List<Item> items = new ArrayList<>(List.of(BUMPER));
        Estimate estimate = new Estimate(items);

        items.add(HEADLIGHT);

        assertThat(estimate.items()).containsExactly(BUMPER);
        assertThat(estimate.total()).isEqualByComparingTo("1200.00");
    }

    @Test
    void theItemsCannotBeChangedThroughTheEstimate() {
        Estimate estimate = new Estimate(new ArrayList<>(List.of(BUMPER)));

        assertThatExceptionOfType(UnsupportedOperationException.class)
                .isThrownBy(() -> estimate.items().add(HEADLIGHT));
    }

    @Test
    void aNullItemIsRefused() {
        assertThatNullPointerException().isThrownBy(() -> new Estimate(Arrays.asList(BUMPER, null)));
    }

    @Test
    void addingAnItemGivesANewEstimateAndKeepsTheOldOne() {
        Estimate estimate = new Estimate(List.of(BUMPER));

        Estimate withHeadlight = estimate.withItem(HEADLIGHT);

        assertThat(withHeadlight.items()).containsExactly(BUMPER, HEADLIGHT);
        assertThat(estimate.items()).containsExactly(BUMPER);
    }

    @Test
    void theItemOfAPartInTheEstimateIsFound() {
        Estimate estimate = new Estimate(List.of(BUMPER, HEADLIGHT));

        assertThat(estimate.itemFor("headlight")).contains(HEADLIGHT);
    }

    @Test
    void aPartNotInTheEstimateHasNoItemAndCostsNothing() {
        Estimate estimate = new Estimate(List.of(BUMPER));

        assertThat(estimate.itemFor("mirror")).isEmpty();
        assertThat(estimate.itemFor("mirror").map(Item::amount).orElse(BigDecimal.ZERO))
                .isZero();
    }
}
