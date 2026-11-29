package br.com.aurora.claims.application;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.claims.adapters.memory.InMemoryClaimRepository;
import br.com.aurora.claims.domain.ClaimId;
import br.com.aurora.claims.domain.IdempotencyKey;
import br.com.aurora.claims.domain.PolicyCover;
import br.com.aurora.claims.domain.VehicleCondition;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;

/** The race of lesson 05-04, kept: two attempts with the same key at the same time. */
class ReportClaimRaceTest {

    private final InMemoryClaimRepository claims = new InMemoryClaimRepository();
    private final List<ClaimId> tows = new CopyOnWriteArrayList<>();

    /** The policy context takes 50 ms to answer, so both attempts look for the key before either one saves. */
    private final ReportClaim reportClaim = new ReportClaim(
            claims,
            (number, plate, eventDate) -> {
                try {
                    Thread.sleep(50);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return PolicyCover.COVERED;
            },
            (claim, plate) -> tows.add(claim),
            event -> {},
            Clock.systemUTC());

    @Test
    void rn10_twoAttemptsAtTheSameTimeReportOneClaimAndSendOneTow() throws Exception {
        ReportClaimCommand command = new ReportClaimCommand(
                new IdempotencyKey("9b2f6e1c-3a4d-4e8f-b1c2-d3e4f5a6b7c8"),
                "AUR-2026-000456",
                "QRS4T56",
                LocalDate.of(2026, 11, 14),
                VehicleCondition.NEEDS_TOW);

        ClaimId first;
        ClaimId second;
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<ClaimId> one = executor.submit(() -> reportClaim.report(command));
            Future<ClaimId> other = executor.submit(() -> reportClaim.report(command));
            first = one.get();
            second = other.get();
        }

        assertThat(second).isEqualTo(first);
        assertThat(claims.findByPolicy("AUR-2026-000456")).hasSize(1);
        assertThat(tows).containsExactly(first);
    }
}
