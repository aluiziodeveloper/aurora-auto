package br.com.aurora.labs.finalcheck;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Exercise 1: a sealed interface, three records, and a switch with no default. */
class TriageTest {

    @Test
    void glassIsLow() {
        assertThat(Triage.severity(new Damage.Glass(true))).isEqualTo(Severity.LOW);
    }

    @ParameterizedTest
    @CsvSource({"4999, MEDIUM", "5000, HIGH"})
    void aCollisionDependsOnTheEstimate(int estimateInReais, Severity expected) {
        assertThat(Triage.severity(new Damage.Collision(estimateInReais))).isEqualTo(expected);
    }

    @Test
    void theftIsHigh() {
        assertThat(Triage.severity(new Damage.Theft())).isEqualTo(Severity.HIGH);
    }
}
