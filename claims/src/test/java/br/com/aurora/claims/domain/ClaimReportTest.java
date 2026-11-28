package br.com.aurora.claims.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.aurora.claims.domain.ClaimEvent.ClaimReported;
import br.com.aurora.claims.domain.ClaimStatus.Reported;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ClaimReportTest {

    private static final ClaimId ID = new ClaimId(UUID.fromString("00000000-0000-0000-0000-000000000001"));
    private static final LocalDate EVENT = LocalDate.of(2026, 11, 2);
    private static final IdempotencyKey KEY = new IdempotencyKey("4f6c1a2e-8d3b-4c5a-9e7f-0a1b2c3d4e5f");

    private static ClaimNotice reportedOn(LocalDate reportedOn) {
        return new ClaimNotice(KEY, "AUR-2026-000123", "BRA2E19", EVENT, VehicleCondition.DRIVABLE, reportedOn);
    }

    @Test
    void rn01_aCoveredNoticeBecomesAReportedClaim() {
        Claim claim = Claim.report(ID, reportedOn(EVENT), PolicyCover.COVERED, NoticeDeadline.GENERAL_CONDITIONS);

        assertThat(claim.id()).isEqualTo(ID);
        assertThat(claim.status()).isEqualTo(new Reported());
        assertThat(claim.reviewReasons()).isEmpty();
        assertThat(claim.pullEvents()).containsExactly(new ClaimReported(reportedOn(EVENT)));
    }

    @Test
    void rn01_aNoticeOutsideTheCoverageIsRefused() {
        assertThatThrownBy(() -> Claim.report(
                        ID, reportedOn(EVENT), PolicyCover.NOT_IN_FORCE, NoticeDeadline.GENERAL_CONDITIONS))
                .isInstanceOf(NoticeRefused.class)
                .hasMessage("The notice was refused: NOT_IN_FORCE");
    }

    @Test
    void rn01_aNoticeForAnotherVehicleIsRefused() {
        assertThatThrownBy(() -> Claim.report(
                        ID, reportedOn(EVENT), PolicyCover.OTHER_VEHICLE, NoticeDeadline.GENERAL_CONDITIONS))
                .isInstanceOf(NoticeRefused.class)
                .hasMessage("The notice was refused: OTHER_VEHICLE");
    }

    @Test
    void rn06_aLateNoticeIsReportedAndGoesToReview() {
        Claim claim = Claim.report(
                ID, reportedOn(LocalDate.of(2026, 12, 3)), PolicyCover.COVERED, NoticeDeadline.GENERAL_CONDITIONS);

        assertThat(claim.status()).isEqualTo(new Reported());
        assertThat(claim.reviewReasons()).containsExactly(ReviewReason.LATE_NOTICE);
    }

    @Test
    void aClaimCannotBeReportedBeforeTheEvent() {
        assertThatThrownBy(() -> reportedOn(EVENT.minusDays(1)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("A claim cannot be reported before the event: 2026-11-01 < 2026-11-02");
    }
}
