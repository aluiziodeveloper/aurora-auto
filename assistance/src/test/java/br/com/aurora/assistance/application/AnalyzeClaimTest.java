package br.com.aurora.assistance.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.aurora.assistance.domain.ClaimAnalysis.NextStep;
import br.com.aurora.assistance.domain.ClaimCase;
import br.com.aurora.assistance.domain.ClaimPart;
import br.com.aurora.assistance.domain.Finding;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.BiFunction;
import org.junit.jupiter.api.Test;

/**
 * The coordinator of the analysis of a claim: code, with the steps and their order written down (lesson 15-03), and the
 * parts that need nothing asked at the same time, on virtual threads (lesson 15-06).
 */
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

    // The specialists answer on threads of their own: what they record must take writes from several at once.
    final List<ClaimPart> asked = new CopyOnWriteArrayList<>();
    final Map<ClaimPart, List<Finding>> received = new ConcurrentHashMap<>();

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
                received.put(part, before);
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
        return coordinator(claim, specialists, Duration.ofSeconds(5));
    }

    AnalyzeClaim coordinator(ClaimCase claim, List<Specialist> specialists, Duration timeout) {
        return new AnalyzeClaim(
                id -> Optional.of(claim).filter(found -> found.id().equals(id)), specialists, timeout);
    }

    // The order the specialists answer in is no longer known; the analysis keeps the order of the flow (fan-in).
    @Test
    void theFindingsComeInTheOrderOfTheFlow() {
        var analysis = coordinator(INC_15, everyPart()).analyze(ID);

        assertThat(asked)
                .containsExactlyInAnyOrder(
                        ClaimPart.COVERAGE, ClaimPart.INSPECTION, ClaimPart.FRAUD, ClaimPart.ASSISTANCE);
        assertThat(analysis.findings())
                .extracting(Finding::part)
                .containsExactly(ClaimPart.COVERAGE, ClaimPart.INSPECTION, ClaimPart.FRAUD, ClaimPart.ASSISTANCE);
    }

    @Test
    void handsEachPartWhatThePartsItNeedsFound() {
        coordinator(INC_15, everyPart()).analyze(ID);

        // The value of the car is in the coverage; the inspection gets it from the code, not from a guess (15-02).
        assertThat(received.get(ClaimPart.INSPECTION))
                .singleElement()
                .satisfies(coverage -> assertThat(coverage.facts()).containsEntry("vehicleValue", "58400.00"));
        // Fraud and assistance read the claim, and need no other part.
        assertThat(received.get(ClaimPart.COVERAGE)).isEmpty();
        assertThat(received.get(ClaimPart.FRAUD)).isEmpty();
        assertThat(received.get(ClaimPart.ASSISTANCE)).isEmpty();
    }

    // Each of the three parts that need nothing waits for the other two: one after the other, none would see them.
    @Test
    void thePartsThatNeedNothingAreAskedAtTheSameTime() {
        var together = new CountDownLatch(3);
        Map<ClaimPart, Boolean> sawTheOthers = new ConcurrentHashMap<>();
        var specialists = new ArrayList<Specialist>();
        for (ClaimPart part : List.of(ClaimPart.COVERAGE, ClaimPart.FRAUD, ClaimPart.ASSISTANCE)) {
            specialists.add(specialist(part, (claim, before) -> {
                together.countDown();
                sawTheOthers.put(part, await(together));
                return new Finding(part, Map.of(), "o especialista de " + part);
            }));
        }
        specialists.add(specialist(ClaimPart.INSPECTION, Map.of()));

        coordinator(INC_15, specialists).analyze(ID);

        assertThat(sawTheOthers)
                .containsOnlyKeys(ClaimPart.COVERAGE, ClaimPart.FRAUD, ClaimPart.ASSISTANCE)
                .doesNotContainValue(false);
    }

    static boolean await(CountDownLatch latch) {
        try {
            return latch.await(2, TimeUnit.SECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    @Test
    void aSpecialistPastTheTimeoutStopsTheAnalysis() {
        var specialists = new ArrayList<>(everyPart());
        specialists.set(1, specialist(ClaimPart.FRAUD, (claim, before) -> {
            sleep(Duration.ofSeconds(5));
            return new Finding(ClaimPart.FRAUD, Map.of(), "tarde demais");
        }));
        long start = System.nanoTime();

        assertThatThrownBy(() ->
                        coordinator(INC_15, specialists, Duration.ofMillis(200)).analyze(ID))
                .isInstanceOf(SpecialistTimedOut.class)
                .hasMessage("the specialist of FRAUD did not answer in PT0.2S");
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(2));
        assertThat(asked).doesNotContain(ClaimPart.INSPECTION);
    }

    static void sleep(Duration duration) {
        try {
            Thread.sleep(duration);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    // The failure of a specialist is the failure of the analysis, as it was: a part that did not answer is no finding.
    @Test
    void aSpecialistThatFailsStopsTheAnalysis() {
        var specialists = new ArrayList<>(everyPart());
        specialists.set(3, specialist(ClaimPart.COVERAGE, (claim, before) -> {
            throw new AssistantModelUnavailable(new IllegalStateException("the policy server is out of reach"));
        }));

        assertThatThrownBy(() -> coordinator(INC_15, specialists).analyze(ID))
                .isInstanceOf(AssistantModelUnavailable.class);
        assertThat(asked).doesNotContain(ClaimPart.INSPECTION);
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

    // RN02 (lesson 15-10): the claims API now shows the total loss the adjustment proposed, before the adjuster
    // declares
    // it. The coordinator sends it to the adjuster, as the declared one.
    @Test
    void aProposedTotalLossGoesToTheAdjuster() {
        var proposed = new ClaimCase(
                ID,
                "AUR-2026-000321",
                "RIO4F27",
                INC_15.eventDate(),
                "NEEDS_TOW",
                "TotalLossProposed",
                new BigDecimal("58400.00"),
                Set.of());

        assertThat(coordinator(proposed, everyPart()).analyze(ID).next()).isEqualTo(NextStep.ADJUSTER);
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
