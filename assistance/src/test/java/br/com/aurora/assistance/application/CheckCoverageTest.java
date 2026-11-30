package br.com.aurora.assistance.application;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.assistance.domain.Coverage;
import br.com.aurora.assistance.domain.CoverageStatus;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class CheckCoverageTest {

    private static final Clock NOV_30 = Clock.fixed(Instant.parse("2026-11-30T12:00:00Z"), ZoneOffset.UTC);

    @Test
    void asksThePolicyForTheCoverageOnTheDayOfTheQuestion() {
        PolicyCoverages policies = (policy, coverage, date) -> {
            assertThat(date).isEqualTo(LocalDate.parse("2026-11-30"));
            return new CoverageStatus(policy, coverage, CoverageStatus.Status.COVERED, new BigDecimal("2500.00"));
        };

        assertThat(new CheckCoverage(policies, NOV_30).check("AUR-2026-000123", Coverage.COLLISION))
                .isEqualTo(new CoverageStatus(
                        "AUR-2026-000123",
                        Coverage.COLLISION,
                        CoverageStatus.Status.COVERED,
                        new BigDecimal("2500.00")));
    }
}
