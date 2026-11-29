package br.com.aurora.claims.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class NoticeDeadlineTest {

    private static final LocalDate EVENT = LocalDate.of(2026, 11, 2);
    private final NoticeDeadline deadline = NoticeDeadline.GENERAL_CONDITIONS;

    @Test
    void aNoticeOnTheDayOfTheEventIsOnTime() {
        assertThat(deadline.isLate(EVENT, EVENT)).isFalse();
    }

    @Test
    void rn06_theThirtiethDayIsStillOnTime() {
        assertThat(deadline.isLate(EVENT, LocalDate.of(2026, 12, 2))).isFalse();
    }

    @Test
    void rn06_theThirtyFirstDayIsLate() {
        assertThat(deadline.isLate(EVENT, LocalDate.of(2026, 12, 3))).isTrue();
    }

    @Test
    void theDeadlineHasAtLeastOneDay() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new NoticeDeadline(0))
                .withMessage("A notice deadline has at least one day: 0");
    }

    @Test
    void aDeadlineOfOneDayExists() {
        assertThat(new NoticeDeadline(1).isLate(EVENT, LocalDate.of(2026, 11, 3)))
                .isFalse();
    }
}
