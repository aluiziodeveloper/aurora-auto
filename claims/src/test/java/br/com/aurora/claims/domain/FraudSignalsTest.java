package br.com.aurora.claims.domain;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.shared.domain.Money;
import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

/** RN16 with the values of D47, each signal on both sides of its border. */
class FraudSignalsTest {

    private static final LocalDate START = LocalDate.of(2026, 1, 10);
    private static final LocalDate EVENT = LocalDate.of(2026, 11, 2);

    private static FraudFacts facts(
            LocalDate start,
            LocalDate event,
            LocalDate reportedOn,
            List<LocalDate> earlierEvents,
            @Nullable String inspection,
            @Nullable String shop) {
        return new FraudFacts(
                start,
                event,
                reportedOn,
                earlierEvents,
                inspection == null ? null : Money.of(inspection),
                shop == null ? null : Money.of(shop));
    }

    private static FraudFacts aCleanCase() {
        return facts(START, EVENT, EVENT.plusDays(1), List.of(), "8000.00", "8000.00");
    }

    private static List<ReviewReason> signalsOf(FraudFacts facts) {
        return List.copyOf(FraudSignals.GENERAL_CONDITIONS.signalsFor(facts));
    }

    @Test
    void aCleanCaseHasNoSignal() {
        assertThat(signalsOf(aCleanCase())).isEmpty();
    }

    @Test
    void rn16_anEventUpTo15DaysAfterTheStartOfTheCoverageIsAnEarlyNotice() {
        assertThat(signalsOf(facts(START, START.plusDays(15), START.plusDays(16), List.of(), null, null)))
                .containsExactly(ReviewReason.EARLY_NOTICE);
        assertThat(signalsOf(facts(START, START.plusDays(16), START.plusDays(17), List.of(), null, null)))
                .isEmpty();
    }

    @Test
    void rn16_aNoticeMoreThan30DaysAfterTheEventIsLate() {
        assertThat(signalsOf(facts(START, EVENT, EVENT.plusDays(31), List.of(), null, null)))
                .containsExactly(ReviewReason.LATE_NOTICE);
        assertThat(signalsOf(facts(START, EVENT, EVENT.plusDays(30), List.of(), null, null)))
                .isEmpty();
    }

    @Test
    void rn16_aShopEstimateMoreThan20PercentAboveTheInspectionIsASignal() {
        assertThat(signalsOf(facts(START, EVENT, EVENT, List.of(), "8000.00", "9600.01")))
                .containsExactly(ReviewReason.ESTIMATE_ABOVE_INSPECTION);
        assertThat(signalsOf(facts(START, EVENT, EVENT, List.of(), "8000.00", "9600.00")))
                .isEmpty();
    }

    @Test
    void rn16_withoutBothEstimatesThereIsNothingToCompare() {
        assertThat(signalsOf(facts(START, EVENT, EVENT, List.of(), null, "9600.01")))
                .isEmpty();
        assertThat(signalsOf(facts(START, EVENT, EVENT, List.of(), "8000.00", null)))
                .isEmpty();
    }

    @Test
    void rn16_twoEarlierClaimsOfThePolicyIn12MonthsAreASignal() {
        LocalDate oneYearBefore = EVENT.minusMonths(12);
        assertThat(signalsOf(facts(START, EVENT, EVENT, List.of(oneYearBefore, EVENT.minusDays(1)), null, null)))
                .containsExactly(ReviewReason.REPEATED_CLAIMS);
        assertThat(signalsOf(facts(START, EVENT, EVENT, List.of(EVENT.minusDays(1)), null, null)))
                .isEmpty();
        assertThat(signalsOf(facts(
                        START, EVENT, EVENT, List.of(oneYearBefore.minusDays(1), EVENT.minusDays(1)), null, null)))
                .isEmpty();
    }

    @Test
    void rn16_theSignalsAddUp() {
        FraudFacts everything = facts(
                START,
                START.plusDays(3),
                START.plusDays(40),
                List.of(START.plusDays(1), START.plusDays(2)),
                "8000.00",
                "12000.00");

        assertThat(signalsOf(everything))
                .containsExactly(
                        ReviewReason.LATE_NOTICE,
                        ReviewReason.EARLY_NOTICE,
                        ReviewReason.ESTIMATE_ABOVE_INSPECTION,
                        ReviewReason.REPEATED_CLAIMS);
    }
}
