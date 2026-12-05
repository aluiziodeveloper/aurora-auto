package br.com.aurora.assistance.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.aurora.assistance.domain.ClaimAnalysis.NextStep;
import br.com.aurora.assistance.domain.ClaimCase;
import br.com.aurora.assistance.domain.ClaimPart;
import br.com.aurora.assistance.domain.Finding;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiFunction;
import org.junit.jupiter.api.Test;

/** The coordinator of the analysis of a claim: code, with the steps and their order written down (lesson 15-03). */
class AnalyzeClaimTest {

    static final UUID ID = UUID.fromString("00000000-0000-0000-0000-000000000321");

    // The claim of INC-15 (lesson 15-01) as the claims API shows it after the inspection: already a total loss.
    static final ClaimCase INC_15 = new ClaimCase(
            ID,
            "AUR-2026-000321",
            "RIO4F27",
            LocalDate.parse("2026-12-04"),
            "NEEDS_TOW",
            "TotalLoss",
            new BigDecimal("58400.00"),
            Set.of());

    final List<ClaimPart> asked = new ArrayList<>();
    final List<List<Finding>> received = new ArrayList<>();

    Specialist specialist(ClaimPart part, Map<String, String> facts) {
        return specialist(part, (claim, before) -> new Finding(part, facts, "o especialista de " + part));
    }

    Specialist specialist(ClaimPart part, BiFunction<ClaimCase, List<Finding>, Finding> answer) {
        return new Specialist() {
            @Override
            public ClaimPart part() {
                return part;
            }

            @Override
            public Finding analyze(ClaimCase claim, List<Finding> before) {
                asked.add(part);
                received.add(before);
                return answer.apply(claim, before);
            }
        };
    }

    List<Specialist> everyPart() {
        return List.of(
                specialist(ClaimPart.ASSISTANCE, Map.of("tow", "entregue na oficina Centro")),
                specialist(ClaimPart.FRAUD, Map.of()),
                specialist(ClaimPart.INSPECTION, Map.of("repairEstimate", "47300.00")),
                specialist(ClaimPart.COVERAGE, Map.of("vehicleValue", "58400.00")));
    }

    AnalyzeClaim coordinator(ClaimCase claim, List<Specialist> specialists) {
        return new AnalyzeClaim(
                id -> Optional.of(claim).filter(found -> found.id().equals(id)), specialists);
    }

    @Test
    void asksThePartsInTheOrderOfTheFlow() {
        var analysis = coordinator(INC_15, everyPart()).analyze(ID);

        assertThat(asked)
                .containsExactly(ClaimPart.COVERAGE, ClaimPart.INSPECTION, ClaimPart.FRAUD, ClaimPart.ASSISTANCE);
        assertThat(analysis.findings())
                .extracting(Finding::part)
                .containsExactly(ClaimPart.COVERAGE, ClaimPart.INSPECTION, ClaimPart.FRAUD, ClaimPart.ASSISTANCE);
    }

    @Test
    void handsEachPartWhatTheEarlierPartsFound() {
        coordinator(INC_15, everyPart()).analyze(ID);

        // The value of the car is in the coverage; the inspection gets it from the code, not from a guess (15-02).
        assertThat(received.get(0)).isEmpty();
        assertThat(received.get(1))
                .singleElement()
                .satisfies(coverage -> assertThat(coverage.facts()).containsEntry("vehicleValue", "58400.00"));
        assertThat(received.get(3)).hasSize(3);
    }

    @Test
    void theTotalLossOfInc15GoesToTheAdjuster() {
        var inAdjustment = new ClaimCase(
                ID,
                "AUR-2026-000321",
                "RIO4F27",
                INC_15.eventDate(),
                "NEEDS_TOW",
                "InAdjustment",
                new BigDecimal("4300.00"),
                Set.of());
        var earlyNotice = new ClaimCase(
                ID,
                "AUR-2026-000321",
                "RIO4F27",
                INC_15.eventDate(),
                "NEEDS_TOW",
                "InAdjustment",
                new BigDecimal("4300.00"),
                Set.of("EARLY_NOTICE"));

        // RN02: a total loss always goes through a person; RN16: so does a claim with a fraud signal.
        assertThat(coordinator(INC_15, everyPart()).analyze(ID).next()).isEqualTo(NextStep.ADJUSTER);
        assertThat(coordinator(inAdjustment, everyPart()).analyze(ID).next()).isEqualTo(NextStep.FOLLOWS);
        assertThat(coordinator(earlyNotice, everyPart()).analyze(ID).next()).isEqualTo(NextStep.ADJUSTER);
    }

    @Test
    void aFindingOfAnotherPartIsRefused() {
        var specialists = new ArrayList<>(everyPart());
        specialists.set(
                3,
                specialist(
                        ClaimPart.COVERAGE,
                        (claim, before) -> new Finding(ClaimPart.INSPECTION, Map.of(), "perda total")));

        assertThatThrownBy(() -> coordinator(INC_15, specialists).analyze(ID))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("the specialist of COVERAGE answered for INSPECTION");
    }

    @Test
    void everyPartHasExactlyOneSpecialist() {
        var missing = everyPart().subList(1, 4);
        var twice = new ArrayList<>(everyPart());
        twice.add(specialist(ClaimPart.FRAUD, Map.of()));

        assertThatThrownBy(() -> coordinator(INC_15, missing))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("no specialist of ASSISTANCE");
        assertThatThrownBy(() -> coordinator(INC_15, twice))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("two specialists of FRAUD");
    }

    @Test
    void aClaimTheClaimsContextDoesNotKnowIsRefused() {
        var unknown = UUID.fromString("00000000-0000-0000-0000-000000000999");

        assertThatThrownBy(() -> coordinator(INC_15, everyPart()).analyze(unknown))
                .isInstanceOf(UnknownClaim.class)
                .hasMessage("no claim " + unknown);
        assertThat(asked).isEmpty();
    }
}
