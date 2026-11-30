package br.com.aurora.assistance.application;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.assistance.domain.Coverage;
import br.com.aurora.assistance.domain.CoverageList;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;

class ListCoveragesTest {

    private static final Clock NOV_30 = Clock.fixed(Instant.parse("2026-11-30T12:00:00Z"), ZoneOffset.UTC);

    @Test
    void asksThePolicyForItsCoveragesOnTheDayOfTheQuestion() {
        PolicyCoverageLists policies = (policy, date) -> {
            assertThat(date).isEqualTo(LocalDate.parse("2026-11-30"));
            return new CoverageList(
                    policy,
                    CoverageList.Status.IN_FORCE,
                    List.of(new CoverageList.Line(Coverage.COLLISION, new BigDecimal("2500.00"))));
        };

        assertThat(new ListCoverages(policies, NOV_30).list("AUR-2026-000123"))
                .isEqualTo(new CoverageList(
                        "AUR-2026-000123",
                        CoverageList.Status.IN_FORCE,
                        List.of(new CoverageList.Line(Coverage.COLLISION, new BigDecimal("2500.00")))));
    }
}
