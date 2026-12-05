package br.com.aurora.claims.application;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.claims.adapters.inspection.InspectionContextGateway;
import br.com.aurora.claims.adapters.memory.InMemoryClaimRepository;
import br.com.aurora.claims.adapters.memory.InMemoryRepairEstimateRepository;
import br.com.aurora.claims.adapters.policy.PolicyContextGateway;
import br.com.aurora.claims.domain.ClaimId;
import br.com.aurora.claims.domain.ClaimStatus;
import br.com.aurora.claims.domain.IdempotencyKey;
import br.com.aurora.claims.domain.VehicleCondition;
import br.com.aurora.inspection.adapters.memory.InMemoryInspectionRepository;
import br.com.aurora.inspection.application.CompleteInspection;
import br.com.aurora.inspection.application.InspectionQueries;
import br.com.aurora.inspection.application.InspectionReport;
import br.com.aurora.inspection.application.ScheduleInspection;
import br.com.aurora.policy.adapters.memory.InMemoryPolicyRepository;
import br.com.aurora.policy.adapters.memory.InMemoryVehicleValueTable;
import br.com.aurora.policy.application.PolicyQueries;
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
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

/**
 * The golden master of lesson 04-04, now through the use cases: the same 980 cases and the same approved file. Each
 * case is a policy, a notice, an inspection and an adjustment, with the policy and inspection contexts in memory. A
 * denied case is a policy without collision coverage: the adjustment denies what the policy does not cover. The legacy
 * golden master left with the legacy service (ADR 0003, decision 8).
 */
class AdjustmentGoldenMasterTest {

    private static final Path APPROVED = Path.of("src/test/resources/golden/indemnity.approved.txt");
    private static final Path RECEIVED = Path.of("target/golden/adjustment.received.txt");

    private static final List<String> STATUSES = List.of("IN_ADJUSTMENT", "DENIED");
    private static final List<String> REFERENCE_VALUES = List.of("20000.00", "58400.00", "64990.00", "125000.00");
    private static final List<String> DEDUCTIBLES = Arrays.asList(null, "0.00", "1500.00", "2500.00", "5000.00");
    private static final List<Integer> ESTIMATE_PERCENTS = List.of(0, 1, 5, 10, 25, 50, 74, 75, 76, 90, 100, 150);
    private static final int RANDOM_CASES = 500;
    private static final long SEED = 20261128L;

    private static final Clock CLOCK =
            Clock.fixed(Instant.parse("2026-11-03T12:00:00Z"), ZoneId.of("America/Sao_Paulo"));
    private static final LocalDate EVENT = LocalDate.of(2026, 11, 2);

    @Test
    void everyCaseMatchesTheApprovedOutput() throws IOException {
        List<String> received = new ArrayList<>();
        for (String[] c : cases()) {
            received.add(String.format(
                    "%s reference=%s deductible=%s estimate=%s -> %s", c[0], c[1], c[2], c[3], adjust(c)));
        }
        Files.createDirectories(RECEIVED.getParent());
        Files.write(RECEIVED, received);

        List<String> approved = Files.readAllLines(APPROVED);
        assertThat(differences(approved, received))
                .as("lines that differ from %s (%d approved, %d received)", APPROVED, approved.size(), received.size())
                .isEmpty();
    }

    /** One case from the notice to the adjustment, in the words of the approved file: the loss type and the amount. */
    private static String adjust(String[] c) {
        InMemoryPolicyRepository policies = new InMemoryPolicyRepository();
        InMemoryVehicleValueTable table = new InMemoryVehicleValueTable();
        policies.save(policy(c[0], c[2]));
        table.put(LicensePlate.parse("BRA2E19"), Money.of(c[1]));
        PolicyContextGateway policyContext = new PolicyContextGateway(new PolicyQueries(policies, table));
        InMemoryInspectionRepository inspections = new InMemoryInspectionRepository();
        InMemoryClaimRepository claims = new InMemoryClaimRepository();
        ClaimEventPublisher publisher = event -> {};

        ClaimId id = new ReportClaim(claims, policyContext, (claim, plate) -> {}, publisher, CLOCK)
                .report(new ReportClaimCommand(
                        new IdempotencyKey("golden"), "AUR-2026-000123", "BRA2E19", EVENT, VehicleCondition.DRIVABLE));
        InspectionContextGateway inspectionContext =
                new InspectionContextGateway(new ScheduleInspection(inspections), new InspectionQueries(inspections));
        new StartInspection(claims, inspectionContext).start(id);
        InspectionReport report = new CompleteInspection(inspections, event -> {})
                .complete(inspections.findByClaim(id.value()).orElseThrow().id(), Money.of(c[3]));
        ScreenClaim screenClaim = new ScreenClaim(
                claims, policyContext, inspectionContext, new InMemoryRepairEstimateRepository(), publisher, CLOCK);
        new AdjustClaim(claims, screenClaim, policyContext, publisher, CLOCK)
                .adjust(new ClaimId(report.claim()), report.damageEstimate());

        return switch (claims.find(id).orElseThrow().status()) {
            // RN02 (lesson 15-10): the adjustment proposes the total loss; the amount is the same, and the person
            // decides.
            case ClaimStatus.TotalLossProposed total ->
                "TOTAL " + total.indemnity().amount();
            case ClaimStatus.RepairAuthorized repair ->
                "PARTIAL " + repair.indemnity().amount();
            case ClaimStatus.Denied denied -> "null 0.00";
            case ClaimStatus other -> throw new IllegalStateException("not adjusted: " + other);
        };
    }

    private static Policy policy(String status, @Nullable String deductible) {
        Money amount = deductible == null ? Money.ZERO : Money.of(deductible);
        CoverageType type = status.equals("DENIED") ? CoverageType.GLASS : CoverageType.COLLISION;
        return new Policy(
                PolicyNumber.parse("AUR-2026-000123"),
                LicensePlate.parse("BRA2E19"),
                new CoveragePeriod(LocalDate.parse("2026-01-10"), LocalDate.parse("2027-01-10")),
                AdjustmentFactor.of("1.00"),
                Coverages.of(List.of(new Coverage(type, new Deductible(amount)))));
    }

    /** Only the lines that changed, with their number: a regression shows where, not the whole file. */
    private static List<String> differences(List<String> approved, List<String> received) {
        List<String> differences = new ArrayList<>();
        for (int i = 0; i < Math.max(approved.size(), received.size()); i++) {
            String before = i < approved.size() ? approved.get(i) : "(missing)";
            String after = i < received.size() ? received.get(i) : "(missing)";
            if (!before.equals(after)) {
                differences.add("line " + (i + 1) + ": " + before + "  =>  " + after);
            }
        }
        return differences;
    }

    /** The cases of lesson 04-04: the grid of borders, then random cases from the same seed. */
    private static List<String[]> cases() {
        List<String[]> cases = new ArrayList<>();
        for (String status : STATUSES) {
            for (String reference : REFERENCE_VALUES) {
                for (String deductible : DEDUCTIBLES) {
                    for (int percent : ESTIMATE_PERCENTS) {
                        BigDecimal estimate = new BigDecimal(reference)
                                .multiply(BigDecimal.valueOf(percent))
                                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_EVEN);
                        cases.add(new String[] {status, reference, deductible, estimate.toPlainString()});
                    }
                }
            }
        }
        Random random = new Random(SEED);
        for (int i = 0; i < RANDOM_CASES; i++) {
            BigDecimal reference = BigDecimal.valueOf(1_000_000 + random.nextInt(19_000_000), 2);
            String deductible = DEDUCTIBLES.get(random.nextInt(DEDUCTIBLES.size()));
            BigDecimal estimate =
                    BigDecimal.valueOf(random.nextInt(reference.unscaledValue().intValueExact() * 3 / 2), 2);
            cases.add(new String[] {"IN_ADJUSTMENT", reference.toPlainString(), deductible, estimate.toPlainString()});
        }
        return cases;
    }
}
