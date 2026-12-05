package br.com.aurora;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.claims.application.ClaimRepository;
import br.com.aurora.claims.application.ReportClaim;
import br.com.aurora.claims.application.ReportClaimCommand;
import br.com.aurora.claims.application.StartInspection;
import br.com.aurora.claims.domain.ClaimId;
import br.com.aurora.claims.domain.ClaimStatus;
import br.com.aurora.claims.domain.IdempotencyKey;
import br.com.aurora.claims.domain.VehicleCondition;
import br.com.aurora.inspection.application.CompleteInspection;
import br.com.aurora.inspection.application.InspectionRepository;
import br.com.aurora.policy.adapters.memory.InMemoryPolicyRepository;
import br.com.aurora.policy.adapters.memory.InMemoryVehicleValueTable;
import br.com.aurora.policy.domain.AdjustmentFactor;
import br.com.aurora.policy.domain.Coverage;
import br.com.aurora.policy.domain.CoveragePeriod;
import br.com.aurora.policy.domain.CoverageType;
import br.com.aurora.policy.domain.Coverages;
import br.com.aurora.policy.domain.Deductible;
import br.com.aurora.policy.domain.LicensePlate;
import br.com.aurora.policy.domain.Policy;
import br.com.aurora.policy.domain.PolicyNumber;
import br.com.aurora.shared.domain.Money;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * The back office with its real beans, over PostgreSQL: from the notice to the adjustment, through the event, and to the
 * adjuster's declaration of the total loss, through the API (lesson 15-10).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class BackofficeApplicationIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("pgvector/pgvector:0.8.7-pg18-trixie");

    @Autowired
    InMemoryPolicyRepository policies;

    @Autowired
    InMemoryVehicleValueTable table;

    @Autowired
    ReportClaim reportClaim;

    @Autowired
    StartInspection startInspection;

    @Autowired
    InspectionRepository inspections;

    @Autowired
    CompleteInspection completeInspection;

    @Autowired
    ClaimRepository claims;

    @Autowired
    MockMvcTester api;

    @Test
    // RN02 (lesson 15-10): the clean claim of a total loss, with no signal of RN16. The adjustment proposes it, and
    // only
    // the adjuster declares it, once. Before, the completed inspection declared it alone.
    void rn02_theCompletedInspectionProposesTheTotalLossAndTheAdjusterDeclaresIt() {
        LocalDate yesterday = LocalDate.now().minusDays(1);
        policies.save(new Policy(
                PolicyNumber.parse("AUR-2026-000123"),
                LicensePlate.parse("BRA2E19"),
                new CoveragePeriod(yesterday.minusMonths(6), yesterday.plusMonths(6)),
                AdjustmentFactor.of("1.00"),
                Coverages.of(List.of(new Coverage(CoverageType.COLLISION, new Deductible(Money.of("2500.00")))))));
        table.put(LicensePlate.parse("BRA2E19"), Money.of("58400.00"));

        ClaimId claim = reportClaim.report(new ReportClaimCommand(
                new IdempotencyKey("7d1e2f3a-4b5c-4d6e-8f90-a1b2c3d4e5f6"),
                "AUR-2026-000123",
                "BRA2E19",
                yesterday,
                VehicleCondition.NEEDS_TOW));
        startInspection.start(claim);
        var inspection = inspections.findByClaim(claim.value()).orElseThrow();

        completeInspection.complete(inspection.id(), Money.of("47300.00"));

        assertThat(claims.find(claim).orElseThrow().status())
                .isEqualTo(new ClaimStatus.TotalLossProposed(Money.of("58400.00")));
        String declaration = "/claims/" + claim.value() + "/total-loss-declaration";
        assertThat(api.post().uri(declaration))
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .extractingPath("$.status")
                .isEqualTo("TotalLoss");
        assertThat(api.post().uri(declaration))
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson()
                .extractingPath("$.detail")
                .isEqualTo("a claim TotalLoss cannot be declared a total loss");
        assertThat(claims.find(claim).orElseThrow().status())
                .isEqualTo(new ClaimStatus.TotalLoss(Money.of("58400.00")));
    }
}
