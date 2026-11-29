package br.com.aurora.claims.domain;

import br.com.aurora.shared.domain.Money;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Period;
import java.util.EnumSet;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * RN16: deterministic rules that mark a claim for a person's review. They never refuse a notice, and no model decides
 * fraud: each signal is a comparison a person can check.
 */
public record FraudSignals(
        int earlyNoticeDays,
        NoticeDeadline deadline,
        BigDecimal estimateTolerance,
        int repeatedClaims,
        Period repeatedClaimsWindow) {

    /** The Aurora general conditions (fictitious, D47): 15 days, 30 days, 20% and two claims in 12 months. */
    public static final FraudSignals GENERAL_CONDITIONS =
            new FraudSignals(15, NoticeDeadline.GENERAL_CONDITIONS, new BigDecimal("1.20"), 2, Period.ofMonths(12));

    public Set<ReviewReason> signalsFor(FraudFacts facts) {
        Set<ReviewReason> signals = EnumSet.noneOf(ReviewReason.class);
        if (deadline.isLate(facts.eventDate(), facts.reportedOn())) {
            signals.add(ReviewReason.LATE_NOTICE);
        }
        if (!facts.eventDate().isAfter(facts.coverageStart().plusDays(earlyNoticeDays))) {
            signals.add(ReviewReason.EARLY_NOTICE);
        }
        if (isAboveTheInspection(facts.inspectionEstimate(), facts.shopEstimate())) {
            signals.add(ReviewReason.ESTIMATE_ABOVE_INSPECTION);
        }
        if (earlierClaimsInTheWindow(facts) >= repeatedClaims) {
            signals.add(ReviewReason.REPEATED_CLAIMS);
        }
        return signals;
    }

    private boolean isAboveTheInspection(@Nullable Money inspection, @Nullable Money shop) {
        if (inspection == null || shop == null) {
            return false;
        }
        return inspection.times(estimateTolerance).isLessThan(shop);
    }

    private long earlierClaimsInTheWindow(FraudFacts facts) {
        LocalDate from = facts.eventDate().minus(repeatedClaimsWindow);
        return facts.earlierEventsOfThePolicy().stream()
                .filter(event -> !event.isBefore(from) && event.isBefore(facts.eventDate()))
                .count();
    }
}
