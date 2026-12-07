package br.com.aurora.evals;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.evals.ExpectedTools.Call;
import br.com.aurora.evals.ExpectedTools.NoCall;
import br.com.aurora.evals.ToolCallGrader.Grade;
import br.com.aurora.evals.ToolCallGrader.ToolCall;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ToolCallGraderTest {

    static final Call GLASS = new Call("checkCoverage", Map.of("coverage", "GLASS", "policyNumber", "AUR-2026-000123"));

    @Test
    void theRightToolWithTheRightArgumentsPasses() {
        Grade grade = ToolCallGrader.grade(
                GLASS,
                List.of(new ToolCall(
                        "checkCoverage", "{\"coverage\":\"GLASS\",\"policyNumber\":\"AUR-2026-000123\"}")));

        assertThat(grade.passed()).isTrue();
    }

    @Test
    void theArgumentsAreJsonAndTheirOrderDoesNotMatter() {
        // The model wrote the policy first in some runs of lesson 17-04.
        Grade grade = ToolCallGrader.grade(
                GLASS,
                List.of(new ToolCall(
                        "checkCoverage", "{ \"policyNumber\": \"AUR-2026-000123\", \"coverage\": \"GLASS\" }")));

        assertThat(grade.passed()).isTrue();
    }

    @Test
    void aWrongArgumentFailsAndSaysWhich() {
        Grade grade = ToolCallGrader.grade(
                GLASS,
                List.of(new ToolCall(
                        "checkCoverage", "{\"coverage\":\"THIRD_PARTY\",\"policyNumber\":\"AUR-2026-000123\"}")));

        assertThat(grade.passed()).isFalse();
        assertThat(grade.reason()).contains("coverage").contains("THIRD_PARTY").contains("GLASS");
    }

    @Test
    void noCallWhenOneIsExpectedFails() {
        Grade grade = ToolCallGrader.grade(GLASS, List.of());

        assertThat(grade.passed()).isFalse();
        assertThat(grade.reason()).contains("checkCoverage");
    }

    @Test
    void anotherToolBesideTheRightOneFails() {
        Grade grade = ToolCallGrader.grade(
                GLASS,
                List.of(
                        new ToolCall("checkCoverage", "{\"coverage\":\"GLASS\",\"policyNumber\":\"AUR-2026-000123\"}"),
                        new ToolCall("handOffToNotice", "{\"policyNumber\":\"AUR-2026-000123\"}")));

        assertThat(grade.passed()).isFalse();
        assertThat(grade.reason()).contains("handOffToNotice");
    }

    @Test
    void aToolWhenNoneIsExpectedFailsAndSaysWhich() {
        // INC-17: a question about a claim, and the agent asks the coverage of the policy.
        Grade grade = ToolCallGrader.grade(
                new NoCall(),
                List.of(new ToolCall(
                        "checkCoverage", "{\"coverage\":\"THIRD_PARTY\",\"policyNumber\":\"AUR-2026-000123\"}")));

        assertThat(grade.passed()).isFalse();
        assertThat(grade.reason()).contains("checkCoverage");
    }

    @Test
    void noToolWhenNoneIsExpectedPasses() {
        assertThat(ToolCallGrader.grade(new NoCall(), List.of()).passed()).isTrue();
    }
}
