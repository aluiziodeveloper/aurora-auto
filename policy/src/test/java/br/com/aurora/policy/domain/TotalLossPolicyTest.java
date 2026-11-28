package br.com.aurora.policy.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.aurora.shared.domain.Money;
import java.math.BigDecimal;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import org.junit.jupiter.api.Test;

class TotalLossPolicyTest {

    private static final TotalLossPolicy RN08 = TotalLossPolicy.GENERAL_CONDITIONS;
    private static final ReferenceValue CAR = new ReferenceValue(Money.of("58400.00"));

    @Test
    void exactlySeventyFivePercentIsATotalLoss() {
        assertThat(RN08.isTotalLoss(Money.of("43800.00"), CAR)).isTrue();
    }

    @Test
    void oneCentBelowSeventyFivePercentIsARepair() {
        assertThat(RN08.isTotalLoss(Money.of("43799.99"), CAR)).isFalse();
    }

    @Test
    void aboveSeventyFivePercentIsATotalLoss() {
        assertThat(RN08.isTotalLoss(Money.of("47300.00"), CAR)).isTrue();
    }

    @Test
    void aLimitBetweenTwoCentsIsNotRounded() {
        // 14428.58 x 0.75 = 10821.435: the first cent that reaches it is 10821.44
        var car = new ReferenceValue(Money.of("14428.58"));
        assertThat(RN08.isTotalLoss(Money.of("10821.43"), car)).isFalse();
        assertThat(RN08.isTotalLoss(Money.of("10821.44"), car)).isTrue();
    }

    @Test
    void theShareIsAboveZeroAndAtMostOne() {
        assertThatThrownBy(() -> new TotalLossPolicy(BigDecimal.ZERO))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("The total loss share must be above 0 and at most 1: 0");
        assertThatThrownBy(() -> new TotalLossPolicy(new BigDecimal("1.01")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("The total loss share must be above 0 and at most 1: 1.01");
    }

    @Property
    void aBiggerEstimateIsNeverLessOfATotalLoss(
            @ForAll("amounts") Money estimate, @ForAll("amounts") Money more, @ForAll("amounts") Money reference) {
        var car = new ReferenceValue(reference);
        if (RN08.isTotalLoss(estimate, car)) {
            assertThat(RN08.isTotalLoss(estimate.plus(more), car)).isTrue();
        }
    }

    @Property
    void anEstimateOfTheWholeCarIsAlwaysATotalLoss(@ForAll("amounts") Money reference) {
        assertThat(RN08.isTotalLoss(reference, new ReferenceValue(reference))).isTrue();
    }

    /** From zero to one million reais, always with cents. */
    @Provide
    Arbitrary<Money> amounts() {
        return Arbitraries.bigDecimals()
                .between(BigDecimal.ZERO, new BigDecimal("1000000.00"))
                .ofScale(2)
                .map(Money::new);
    }
}
