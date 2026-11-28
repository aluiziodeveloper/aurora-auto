package br.com.aurora.claims.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class ClaimNoticeTest {

    private static final IdempotencyKey KEY = new IdempotencyKey("9b2f6e1c-3a4d-4e8f-b1c2-d3e4f5a6b7c8");
    private static final LocalDate EVENT = LocalDate.of(2026, 11, 14);

    private static ClaimNotice notice(String plate, LocalDate reportedOn) {
        return new ClaimNotice(KEY, "AUR-2026-000456", plate, EVENT, VehicleCondition.NEEDS_TOW, reportedOn);
    }

    @Test
    void rn10_anAttemptOnTheNextDayIsTheSameRequest() {
        assertThat(notice("QRS4T56", EVENT).sameRequestAs(notice("QRS4T56", EVENT.plusDays(1))))
                .isTrue();
    }

    @Test
    void rn10_anotherPlateWithTheSameKeyIsAnotherRequest() {
        assertThat(notice("QRS4T56", EVENT).sameRequestAs(notice("BRA2E19", EVENT)))
                .isFalse();
    }

    @Test
    void anIdempotencyKeyIsNotBlankNorLongerThan64Characters() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new IdempotencyKey(" "))
                .withMessage("An idempotency key has 1 to 64 characters and no blanks around them");
        assertThatIllegalArgumentException().isThrownBy(() -> new IdempotencyKey("k".repeat(65)));
        assertThatIllegalArgumentException().isThrownBy(() -> new IdempotencyKey(" key"));
    }
}
