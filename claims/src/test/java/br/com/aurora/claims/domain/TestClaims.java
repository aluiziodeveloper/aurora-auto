package br.com.aurora.claims.domain;

import java.time.LocalDate;
import java.util.UUID;

/** A claim just reported, for the tests of the later steps. Its report event is checked in {@link ClaimReportTest}. */
final class TestClaims {

    private TestClaims() {}

    static Claim reported() {
        Claim claim = Claim.report(
                new ClaimId(UUID.randomUUID()),
                new ClaimNotice(
                        new IdempotencyKey(UUID.randomUUID().toString()),
                        "AUR-2026-000123",
                        "BRA2E19",
                        LocalDate.of(2026, 11, 2),
                        VehicleCondition.DRIVABLE,
                        LocalDate.of(2026, 11, 3)),
                PolicyCover.COVERED,
                NoticeDeadline.GENERAL_CONDITIONS);
        claim.pullEvents();
        return claim;
    }
}
