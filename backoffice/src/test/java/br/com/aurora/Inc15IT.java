package br.com.aurora;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.claims.application.ClaimRepository;
import br.com.aurora.claims.application.ReportClaim;
import br.com.aurora.claims.application.ReportClaimCommand;
import br.com.aurora.claims.application.StartInspection;
import br.com.aurora.claims.domain.Claim;
import br.com.aurora.claims.domain.ClaimEvent.TotalLossDeclared;
import br.com.aurora.claims.domain.ClaimId;
import br.com.aurora.claims.domain.ClaimStatus.InAdjustment;
import br.com.aurora.claims.domain.IdempotencyKey;
import br.com.aurora.claims.domain.ReviewReason;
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
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.PayloadApplicationEvent;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * INC-15 (lessons 15-01 and 15-07) over the real back office: a policy that began three days before the accident, and
 * an inspection completed with an estimate past 75% of the value of the car. In lesson 15-01, the listener of the
 * inspection declared the total loss on its own, and nothing looked at the signals of RN16. Since lesson 15-07, the
 * adjustment screens the claim first, and a marked claim waits in adjustment for a person.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@RecordApplicationEvents
class Inc15IT {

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
    ApplicationEvents events;

    @Autowired
    MockMvcTester api;

    @Test
    void theCompletedInspectionScreensTheClaimAndTheTotalLossWaitsForAPerson() {
        LocalDate accident = LocalDate.now().minusDays(1);
        LocalDate start = accident.minusDays(3);
        policies.save(new Policy(
                PolicyNumber.parse("AUR-2026-000321"),
                LicensePlate.parse("RIO4F27"),
                new CoveragePeriod(start, start.plusYears(1)),
                AdjustmentFactor.of("1.00"),
                Coverages.of(List.of(new Coverage(CoverageType.COLLISION, new Deductible(Money.of("2500.00")))))));
        table.put(LicensePlate.parse("RIO4F27"), Money.of("58400.00"));
        ClaimId id = reportClaim.report(new ReportClaimCommand(
                new IdempotencyKey(UUID.randomUUID().toString()),
                "AUR-2026-000321",
                "RIO4F27",
                accident,
                VehicleCondition.NEEDS_TOW));
        startInspection.start(id);

        completeInspection.complete(
                inspections.findByClaim(id.value()).orElseThrow().id(), Money.of("47300.00"));

        Claim claim = claims.find(id).orElseThrow();
        assertThat(claim.reviewReasons()).containsExactly(ReviewReason.EARLY_NOTICE);
        assertThat(claim.status()).isEqualTo(new InAdjustment(Money.of("47300.00")));
        assertThat(events.stream()
                        .filter(PayloadApplicationEvent.class::isInstance)
                        .map(event -> ((PayloadApplicationEvent<?>) event).getPayload()))
                .noneMatch(TotalLossDeclared.class::isInstance);
        // What the coordinator of the assistance reads (HttpClaimCases): the signal reaches the specialist of fraud.
        assertThat(api.get().uri("/claims/{id}", id.value()))
                .bodyJson()
                .extractingPath("$.reviewReasons")
                .asArray()
                .containsExactly("EARLY_NOTICE");
    }
}
