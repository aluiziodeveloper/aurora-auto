package br.com.aurora;

import static org.assertj.core.api.Assertions.assertThat;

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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** The claims API over the real back office: the answers, and the refusals as ProblemDetail (RFC 9457). */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class ClaimsApiIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("pgvector/pgvector:0.8.7-pg18-trixie");

    private static final LocalDate YESTERDAY = LocalDate.now().minusDays(1);

    @Autowired
    MockMvcTester api;

    @Autowired
    InMemoryPolicyRepository policies;

    @Autowired
    InMemoryVehicleValueTable table;

    @BeforeEach
    void aPolicyInForce() {
        policies.save(new Policy(
                PolicyNumber.parse("AUR-2026-000123"),
                LicensePlate.parse("BRA2E19"),
                new CoveragePeriod(YESTERDAY.minusMonths(6), YESTERDAY.plusMonths(6)),
                AdjustmentFactor.of("1.00"),
                Coverages.of(List.of(new Coverage(CoverageType.COLLISION, new Deductible(Money.of("2500.00")))))));
        table.put(LicensePlate.parse("BRA2E19"), Money.of("58400.00"));
    }

    private static String notice(String policyNumber) {
        return """
                {"policyNumber": "%s", "plate": "BRA2E19", "eventDate": "%s", "vehicle": "DRIVABLE"}""".formatted(policyNumber, YESTERDAY);
    }

    private MvcTestResult report(String key, String body) {
        return api.post()
                .uri("/claims")
                .header("Idempotency-Key", key)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
                .exchange();
    }

    @Test
    void reportsAClaim() {
        MvcTestResult created = report(UUID.randomUUID().toString(), notice("AUR-2026-000123"));

        assertThat(created).hasStatus(HttpStatus.CREATED);
        assertThat(created).headers().containsHeader("Location");
        assertThat(created).bodyJson().extractingPath("$.status").isEqualTo("Reported");
        // What the insured said about the car: the specialist of assistance reads it (lesson 15-04).
        assertThat(created).bodyJson().extractingPath("$.vehicle").isEqualTo("DRIVABLE");
        assertThat(api.get().uri(created.getResponse().getHeader("Location")))
                .bodyJson()
                .extractingPath("$.plate")
                .isEqualTo("BRA2E19");
    }

    @Test
    void rn10_theSameKeyGetsTheSameClaim() {
        String key = UUID.randomUUID().toString();
        MvcTestResult first = report(key, notice("AUR-2026-000123"));
        MvcTestResult again = report(key, notice("AUR-2026-000123"));

        assertThat(again.getResponse().getHeader("Location"))
                .isEqualTo(first.getResponse().getHeader("Location"));
    }

    @Test
    void rn10_theSameKeyWithAnotherNoticeIsRefused() {
        String key = UUID.randomUUID().toString();
        report(key, notice("AUR-2026-000123"));

        MvcTestResult reused = report(key, notice("AUR-2026-000124"));

        assertThat(reused).hasStatus(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(reused).bodyJson().extractingPath("$.title").isEqualTo("Idempotency key reused");
    }

    @Test
    void rn01_aNoticeThePolicyDoesNotCoverIsRefused() {
        MvcTestResult refused = report(UUID.randomUUID().toString(), notice("AUR-2026-999999"));

        assertThat(refused).hasStatus(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(refused).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(refused).bodyJson().extractingPath("$.title").isEqualTo("Notice refused");
        assertThat(refused).bodyJson().extractingPath("$.cover").isEqualTo("POLICY_NOT_FOUND");
    }

    @Test
    void anInvalidKeyIsABadRequest() {
        MvcTestResult invalid = report("x".repeat(65), notice("AUR-2026-000123"));

        assertThat(invalid).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(invalid)
                .bodyJson()
                .extractingPath("$.detail")
                .isEqualTo("An idempotency key has 1 to 64 characters and no blanks around them");
    }

    @Test
    void aMissingFieldIsABadRequest() {
        MvcTestResult invalid = report(UUID.randomUUID().toString(), "{\"plate\": \"BRA2E19\"}");

        assertThat(invalid).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(invalid).bodyJson().extractingPath("$.detail").isEqualTo("The field policyNumber is required");
    }

    @Test
    void aMissingKeyIsABadRequest() {
        MvcTestResult invalid = api.post()
                .uri("/claims")
                .contentType(MediaType.APPLICATION_JSON)
                .content(notice("AUR-2026-000123"))
                .exchange();

        assertThat(invalid).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(invalid).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
    }

    @Test
    void anUnknownClaimIsNotFound() {
        MvcTestResult missing = api.get().uri("/claims/" + UUID.randomUUID()).exchange();

        assertThat(missing).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(missing).bodyJson().extractingPath("$.title").isEqualTo("Claim not found");
    }

    @Test
    void aStepTheClaimCannotTakeIsAConflict() {
        String location = report(UUID.randomUUID().toString(), notice("AUR-2026-000123"))
                .getResponse()
                .getHeader("Location");
        api.post().uri(location + "/inspection").exchange();

        MvcTestResult again = api.post().uri(location + "/inspection").exchange();

        assertThat(again).hasStatus(HttpStatus.CONFLICT);
        assertThat(again).bodyJson().extractingPath("$.detail").isEqualTo("a claim InInspection cannot be inspected");
    }

    @Test
    void revisesARepairEstimate() {
        String claim = report(UUID.randomUUID().toString(), notice("AUR-2026-000123"))
                .getResponse()
                .getHeader("Location");
        MvcTestResult submitted = api.post()
                .uri(claim + "/repair-estimates")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"shop\": \"Oficina Central\", \"amount\": 8000.00}")
                .exchange();
        assertThat(submitted).hasStatus(HttpStatus.CREATED);

        MvcTestResult revised = api.post()
                .uri(submitted.getResponse().getHeader("Location") + "/revisions")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"amount\": 9200.00}")
                .exchange();

        assertThat(revised).hasStatus(HttpStatus.CREATED);
    }

    @Test
    void anUnknownRepairEstimateIsNotFound() {
        MvcTestResult missing = api.post()
                .uri("/repair-estimates/" + UUID.randomUUID() + "/revisions")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"amount\": 9200.00}")
                .exchange();

        assertThat(missing).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(missing).bodyJson().extractingPath("$.title").isEqualTo("Repair estimate not found");
    }

    private String anEstimateOf(String amount) {
        String claim = report(UUID.randomUUID().toString(), notice("AUR-2026-000123"))
                .getResponse()
                .getHeader("Location");
        return api.post()
                .uri(claim + "/repair-estimates")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"shop\": \"Oficina Central\", \"amount\": %s}".formatted(amount))
                .exchange()
                .getResponse()
                .getHeader("Location");
    }

    // RN02: the API tells who authorizes an estimate; the rule is the claims context's, not its client's (lesson
    // 08-10).
    @Test
    void showsARepairEstimateWithWhoAuthorizesIt() {
        MvcTestResult small = api.get().uri(anEstimateOf("3200.00")).exchange();
        MvcTestResult large = api.get().uri(anEstimateOf("7800.00")).exchange();

        assertThat(small).hasStatusOk();
        assertThat(small).bodyJson().extractingPath("$.status").isEqualTo("Open");
        assertThat(small).bodyJson().extractingPath("$.approver").isEqualTo("AUTOMATIC");
        assertThat(large).bodyJson().extractingPath("$.amount").isEqualTo(7800.0);
        assertThat(large).bodyJson().extractingPath("$.approver").isEqualTo("ADJUSTER");
    }

    @Test
    void authorizesARepairEstimateOnce() {
        String estimate = anEstimateOf("3200.00");

        MvcTestResult authorized = api.post().uri(estimate + "/authorization").exchange();
        MvcTestResult again = api.post().uri(estimate + "/authorization").exchange();

        assertThat(authorized).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(api.get().uri(estimate).exchange())
                .bodyJson()
                .extractingPath("$.status")
                .isEqualTo("Authorized");
        assertThat(again).hasStatus(HttpStatus.CONFLICT);
        assertThat(again)
                .bodyJson()
                .extractingPath("$.detail")
                .isEqualTo("Only an open estimate, or one that waits for the adjuster, can be authorized");
    }

    // RN02 (lesson 15-09): the assistant parks the estimate for the adjuster, the shop cannot change it meanwhile, and
    // the adjuster's authorization counts once. Asked twice, the request is one.
    @Test
    void rn02_anEstimateWaitsForTheAdjusterAndIsAuthorizedOnce() {
        String estimate = anEstimateOf("7800.00");

        MvcTestResult requested = api.post().uri(estimate + "/adjuster-request").exchange();
        MvcTestResult again = api.post().uri(estimate + "/adjuster-request").exchange();
        MvcTestResult revised = api.post()
                .uri(estimate + "/revisions")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"amount\": 9200.00}")
                .exchange();

        assertThat(requested).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(again).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(api.get().uri(estimate).exchange())
                .bodyJson()
                .extractingPath("$.status")
                .isEqualTo("AwaitingAdjuster");
        assertThat(revised).hasStatus(HttpStatus.CONFLICT);
        assertThat(api.post().uri(estimate + "/authorization").exchange()).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(api.post().uri(estimate + "/authorization").exchange()).hasStatus(HttpStatus.CONFLICT);
        assertThat(api.post().uri(estimate + "/adjuster-request").exchange()).hasStatus(HttpStatus.CONFLICT);
    }
}
