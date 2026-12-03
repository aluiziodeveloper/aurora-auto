package br.com.aurora.policy.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PolicyQueriesTest {

    private final InMemoryPolicyRepository policies = new InMemoryPolicyRepository();
    private final InMemoryVehicleValueTable table = new InMemoryVehicleValueTable();
    private final PolicyQueries queries = new PolicyQueries(policies, table);

    @BeforeEach
    void aPolicyForTheYear() {
        policies.save(new Policy(
                PolicyNumber.parse("AUR-2026-000123"),
                LicensePlate.parse("BRA2E19"),
                new CoveragePeriod(LocalDate.parse("2026-01-10"), LocalDate.parse("2027-01-10")),
                AdjustmentFactor.of("1.00"),
                Coverages.of(List.of(new Coverage(CoverageType.COLLISION, new Deductible(Money.of("2500.00")))))));
        table.put(LicensePlate.parse("BRA2E19"), Money.of("58400.00"));
    }

    @Test
    void rn01_coversAnEventOfTheVehicleInsideThePeriod() {
        assertThat(queries.coverFor("AUR-2026-000123", "BRA2E19", LocalDate.parse("2026-11-02")))
                .isEqualTo(CoverAnswer.COVERED);
    }

    @Test
    void rn01_doesNotCoverAnEventAfterThePeriod() {
        assertThat(queries.coverFor("AUR-2026-000123", "BRA2E19", LocalDate.parse("2027-01-11")))
                .isEqualTo(CoverAnswer.OUTSIDE_PERIOD);
    }

    @Test
    void rn01_doesNotCoverAnotherVehicle() {
        assertThat(queries.coverFor("AUR-2026-000123", "QRS4T56", LocalDate.parse("2026-11-02")))
                .isEqualTo(CoverAnswer.OTHER_VEHICLE);
    }

    @Test
    void answersUnknownForAPolicyThatDoesNotExist() {
        assertThat(queries.coverFor("AUR-2026-999999", "BRA2E19", LocalDate.parse("2026-11-02")))
                .isEqualTo(CoverAnswer.UNKNOWN_POLICY);
    }

    @Test
    void answersTheIndemnityOfATotalLossWithTheTableValue() {
        assertThat(queries.indemnityFor("AUR-2026-000123", LocalDate.parse("2026-11-02"), Money.of("47300.00")))
                .isEqualTo(new IndemnityAnswer(IndemnityAnswer.Loss.TOTAL, Money.of("58400.00")));
    }

    @Test
    void answersTheIndemnityOfAPartialLossWithoutTheDeductible() {
        assertThat(queries.indemnityFor("AUR-2026-000123", LocalDate.parse("2026-11-02"), Money.of("8000.00")))
                .isEqualTo(new IndemnityAnswer(IndemnityAnswer.Loss.PARTIAL, Money.of("5500.00")));
    }

    @Test
    void answersACoverageOfThePolicyWithItsDeductible() {
        assertThat(queries.coverageOf("AUR-2026-000123", "COLLISION", LocalDate.parse("2026-11-02")))
                .isEqualTo(new CoverageAnswer(CoverageAnswer.Status.COVERED, Money.of("2500.00")));
    }

    @Test
    void answersACoverageThePolicyDoesNotHave() {
        assertThat(queries.coverageOf("AUR-2026-000123", "GLASS", LocalDate.parse("2026-11-02")))
                .isEqualTo(new CoverageAnswer(CoverageAnswer.Status.NOT_COVERED, null));
    }

    @Test
    void answersNoCoverageOutsideThePeriodAndForAnUnknownPolicy() {
        assertThat(queries.coverageOf("AUR-2026-000123", "COLLISION", LocalDate.parse("2027-01-11")))
                .isEqualTo(new CoverageAnswer(CoverageAnswer.Status.OUTSIDE_PERIOD, null));
        assertThat(queries.coverageOf("AUR-2026-999999", "COLLISION", LocalDate.parse("2026-11-02")))
                .isEqualTo(new CoverageAnswer(CoverageAnswer.Status.UNKNOWN_POLICY, null));
    }

    @Test
    void listsTheCoveragesOfThePolicyWithTheirDeductibles() {
        Policy policy = policies.find(PolicyNumber.parse("AUR-2026-000123")).orElseThrow();
        policy.endorse(
                new Coverage(CoverageType.GLASS, new Deductible(Money.of("400.00"))), LocalDate.parse("2026-03-01"));
        policies.save(policy);

        assertThat(queries.coveragesOf("AUR-2026-000123", LocalDate.parse("2026-11-02")))
                .isEqualTo(new CoveragesAnswer(
                        CoveragesAnswer.Status.IN_FORCE,
                        List.of(
                                new CoveragesAnswer.Line("COLLISION", Money.of("2500.00")),
                                new CoveragesAnswer.Line("GLASS", Money.of("400.00")))));
    }

    @Test
    void listsNoCoverageOutsideThePeriodAndForAnUnknownPolicy() {
        assertThat(queries.coveragesOf("AUR-2026-000123", LocalDate.parse("2027-01-11")))
                .isEqualTo(new CoveragesAnswer(CoveragesAnswer.Status.OUTSIDE_PERIOD, List.of()));
        assertThat(queries.coveragesOf("AUR-2026-999999", LocalDate.parse("2026-11-02")))
                .isEqualTo(new CoveragesAnswer(CoveragesAnswer.Status.UNKNOWN_POLICY, List.of()));
    }

    // Lesson 11-06: the summary of the policy, which the assistant attaches when it knows who is talking.
    @Test
    void summarizesThePeriodAndTheCoveragesOfToday() {
        assertThat(queries.summaryOf("AUR-2026-000123", LocalDate.parse("2026-11-02")))
                .contains(new PolicySummary(
                        LocalDate.parse("2026-01-10"),
                        LocalDate.parse("2027-01-10"),
                        true,
                        List.of(new CoveragesAnswer.Line("COLLISION", Money.of("2500.00")))));
    }

    @Test
    void summarizesAPolicyOutsideThePeriodWithNoCoverageAndAnUnknownOneWithNothing() {
        assertThat(queries.summaryOf("AUR-2026-000123", LocalDate.parse("2027-01-11")))
                .contains(new PolicySummary(
                        LocalDate.parse("2026-01-10"), LocalDate.parse("2027-01-10"), false, List.of()));
        assertThat(queries.summaryOf("AUR-2026-999999", LocalDate.parse("2026-11-02")))
                .isEmpty();
    }

    @Test
    void refusesAMalformedPlateWithTheMessageOfThePlate() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> queries.coverFor("AUR-2026-000123", "BRA-2E1", LocalDate.parse("2026-11-02")))
                .withMessage("License plate must look like BRA2E19 or ABC1234");
    }
}
