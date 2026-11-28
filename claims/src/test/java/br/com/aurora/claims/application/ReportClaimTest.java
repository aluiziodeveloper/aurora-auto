package br.com.aurora.claims.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.aurora.claims.adapters.memory.InMemoryClaimRepository;
import br.com.aurora.claims.domain.Claim;
import br.com.aurora.claims.domain.ClaimEvent.ClaimReported;
import br.com.aurora.claims.domain.ClaimId;
import br.com.aurora.claims.domain.ClaimNotice;
import br.com.aurora.claims.domain.IdempotencyKey;
import br.com.aurora.claims.domain.NoticeRefused;
import br.com.aurora.claims.domain.PolicyCover;
import br.com.aurora.claims.domain.ReviewReason;
import br.com.aurora.claims.domain.VehicleCondition;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class ReportClaimTest {

    // 2026-11-03 at 09:00 in São Paulo: the day of the notice comes from here, in the insurer's zone.
    private static final Instant NOW = Instant.parse("2026-11-03T12:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneId.of("America/Sao_Paulo"));
    private static final LocalDate EVENT = LocalDate.of(2026, 11, 2);
    private static final IdempotencyKey KEY = new IdempotencyKey("4f6c1a2e-8d3b-4c5a-9e7f-0a1b2c3d4e5f");

    private final InMemoryClaimRepository claims = new InMemoryClaimRepository();
    private final List<PublishedEvent> published = new ArrayList<>();
    private final List<ClaimId> tows = new ArrayList<>();

    private ReportClaim reportClaimWhenThePolicySays(PolicyCover cover) {
        return new ReportClaim(
                claims, (number, plate, eventDate) -> cover, (claim, plate) -> tows.add(claim), published::add, CLOCK);
    }

    private static ReportClaimCommand notice(LocalDate eventDate) {
        return new ReportClaimCommand(KEY, "AUR-2026-000123", "BRA2E19", eventDate, VehicleCondition.DRIVABLE);
    }

    @Test
    void rn01_savesACoveredNoticeAsAReportedClaim() {
        ClaimId id = reportClaimWhenThePolicySays(PolicyCover.COVERED).report(notice(EVENT));

        Claim claim = claims.find(id).orElseThrow();
        assertThat(claim.notice())
                .isEqualTo(new ClaimNotice(
                        KEY,
                        "AUR-2026-000123",
                        "BRA2E19",
                        EVENT,
                        VehicleCondition.DRIVABLE,
                        LocalDate.of(2026, 11, 3)));
        assertThat(claim.reviewReasons()).isEmpty();
    }

    @Test
    void publishesTheReportAfterSavingIt_withTheTimeOfTheClock() {
        ClaimId id = reportClaimWhenThePolicySays(PolicyCover.COVERED).report(notice(EVENT));

        assertThat(published)
                .containsExactly(new PublishedEvent(
                        id, new ClaimReported(claims.find(id).orElseThrow().notice()), NOW));
    }

    @Test
    void sendsATowWhenTheCarDoesNotRun() {
        ReportClaimCommand stuck =
                new ReportClaimCommand(KEY, "AUR-2026-000123", "BRA2E19", EVENT, VehicleCondition.NEEDS_TOW);

        ClaimId id = reportClaimWhenThePolicySays(PolicyCover.COVERED).report(stuck);

        assertThat(tows).containsExactly(id);
    }

    @Test
    void sendsNoTowWhenTheCarRuns() {
        reportClaimWhenThePolicySays(PolicyCover.COVERED).report(notice(EVENT));

        assertThat(tows).isEmpty();
    }

    @Test
    void rn01_aRefusedNoticeSavesAndPublishesNothing() {
        ReportClaim reportClaim = reportClaimWhenThePolicySays(PolicyCover.NOT_IN_FORCE);

        assertThatThrownBy(() -> reportClaim.report(notice(EVENT)))
                .isInstanceOf(NoticeRefused.class)
                .hasMessage("The notice was refused: NOT_IN_FORCE");
        assertThat(published).isEmpty();
        assertThat(tows).isEmpty();
    }

    @Test
    void rn06_theThirtiethDayEndsAtMidnightInBrasilia() {
        // 22:30 on 2026-12-02 in Brasília, the 30th day after the event; already 2026-12-03 in UTC, where servers run.
        Clock utcServer = Clock.fixed(Instant.parse("2026-12-03T01:30:00Z"), ZoneOffset.UTC);
        ReportClaim reportClaim = new ReportClaim(
                claims,
                (number, plate, eventDate) -> PolicyCover.COVERED,
                (claim, plate) -> tows.add(claim),
                published::add,
                utcServer);

        ClaimId id = reportClaim.report(notice(EVENT));

        Claim claim = claims.find(id).orElseThrow();
        assertThat(claim.notice().reportedOn()).isEqualTo(LocalDate.of(2026, 12, 2));
        assertThat(claim.reviewReasons()).isEmpty();
    }

    @Test
    void rn06_aLateNoticeIsSavedForReview() {
        ClaimId id = reportClaimWhenThePolicySays(PolicyCover.COVERED).report(notice(LocalDate.of(2026, 10, 3)));

        assertThat(claims.find(id).orElseThrow().reviewReasons()).containsExactly(ReviewReason.LATE_NOTICE);
    }
}
