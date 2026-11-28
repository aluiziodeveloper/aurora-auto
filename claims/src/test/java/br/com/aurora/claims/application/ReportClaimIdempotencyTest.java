package br.com.aurora.claims.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.aurora.claims.adapters.memory.InMemoryClaimRepository;
import br.com.aurora.claims.domain.ClaimEvent.ClaimReported;
import br.com.aurora.claims.domain.ClaimId;
import br.com.aurora.claims.domain.IdempotencyKey;
import br.com.aurora.claims.domain.PolicyCover;
import br.com.aurora.claims.domain.VehicleCondition;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** RN10 and INC-05: the app repeats a notice when the answer does not arrive. */
class ReportClaimIdempotencyTest {

    private static final Clock CLOCK =
            Clock.fixed(Instant.parse("2026-11-14T15:00:00Z"), ZoneId.of("America/Sao_Paulo"));
    private static final IdempotencyKey KEY = new IdempotencyKey("9b2f6e1c-3a4d-4e8f-b1c2-d3e4f5a6b7c8");
    private static final ReportClaimCommand STUCK_ON_THE_ROAD = new ReportClaimCommand(
            KEY, "AUR-2026-000456", "QRS4T56", LocalDate.of(2026, 11, 14), VehicleCondition.NEEDS_TOW);

    private final List<ClaimId> tows = new ArrayList<>();
    private final List<PublishedEvent> published = new ArrayList<>();
    private final ReportClaim reportClaim = new ReportClaim(
            new InMemoryClaimRepository(),
            (number, plate, eventDate) -> PolicyCover.COVERED,
            (claim, plate) -> tows.add(claim),
            published::add,
            CLOCK);

    @Test
    void inc05_threeAttemptsWithTheSameKeyReportOneClaimAndSendOneTow() {
        ClaimId first = reportClaim.report(STUCK_ON_THE_ROAD);
        ClaimId second = reportClaim.report(STUCK_ON_THE_ROAD);
        ClaimId third = reportClaim.report(STUCK_ON_THE_ROAD);

        assertThat(List.of(second, third)).containsOnly(first);
        assertThat(tows).containsExactly(first);
        assertThat(published)
                .extracting(PublishedEvent::event)
                .hasOnlyElementsOfType(ClaimReported.class)
                .hasSize(1);
    }

    @Test
    void rn10_theSameKeyForAnotherNoticeIsRefused() {
        reportClaim.report(STUCK_ON_THE_ROAD);
        ReportClaimCommand anotherCar = new ReportClaimCommand(
                KEY, "AUR-2026-000456", "BRA2E19", LocalDate.of(2026, 11, 14), VehicleCondition.NEEDS_TOW);

        assertThatThrownBy(() -> reportClaim.report(anotherCar))
                .isInstanceOf(IdempotencyKeyReused.class)
                .hasMessage("The idempotency key 9b2f6e1c-3a4d-4e8f-b1c2-d3e4f5a6b7c8 was used for another notice");
        assertThat(tows).hasSize(1);
    }

    @Test
    void rn10_anotherKeyIsAnotherNotice() {
        ClaimId first = reportClaim.report(STUCK_ON_THE_ROAD);
        ClaimId second = reportClaim.report(new ReportClaimCommand(
                new IdempotencyKey("0c1d2e3f-4a5b-4c6d-8e7f-9a0b1c2d3e4f"),
                "AUR-2026-000456",
                "QRS4T56",
                LocalDate.of(2026, 11, 14),
                VehicleCondition.NEEDS_TOW));

        assertThat(second).isNotEqualTo(first);
        assertThat(tows).containsExactly(first, second);
    }
}
