package br.com.aurora.evals;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.evals.EvalGate.Score;
import br.com.aurora.evals.EvalGate.Verdict;
import java.util.Map;
import org.junit.jupiter.api.Test;

class EvalGateTest {

    @Test
    void theScoresOfPromptV8Pass() {
        // Lesson 17-06: coverage 15/15, claim-status 4/5.
        Verdict verdict = EvalGate.check(Map.of("coverage", new Score(15, 15), "claim-status", new Score(4, 5)));

        assertThat(verdict.passed()).isTrue();
    }

    @Test
    void theScoresOfPromptV9FailOnTheClaimFamily() {
        // Lesson 17-06: coverage 15/15, claim-status 2/5. In all, 17 of 20: 85%.
        Verdict verdict = EvalGate.check(Map.of("coverage", new Score(15, 15), "claim-status", new Score(2, 5)));

        assertThat(verdict.passed()).isFalse();
        assertThat(verdict.failures()).singleElement().asString().contains("claim-status 2/5");
    }

    @Test
    void oneMissInTheCoverageFamilyFails() {
        // The coverage cases come from the domain: each one has a single right call.
        Verdict verdict = EvalGate.check(Map.of("coverage", new Score(14, 15), "claim-status", new Score(5, 5)));

        assertThat(verdict.passed()).isFalse();
        assertThat(verdict.failures()).singleElement().asString().contains("coverage 14/15");
    }

    @Test
    void aFamilyWithNoThresholdFails() {
        // A new family of cases must come with its threshold, or it would be measured and never gate anything.
        Verdict verdict = EvalGate.check(Map.of("coverage", new Score(15, 15), "claim-amount", new Score(3, 3)));

        assertThat(verdict.passed()).isFalse();
        assertThat(verdict.failures()).singleElement().asString().contains("claim-amount");
    }
}
