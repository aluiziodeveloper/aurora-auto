package br.com.aurora.assistance.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** What each part of the analysis needs from the others: the coordinator asks in parallel what needs nothing (15-06). */
class ClaimPartTest {

    // The inspection compares the estimate with the value of the car, which is in the coverage (lesson 15-02).
    @Test
    void theInspectionNeedsTheCoverage() {
        assertThat(ClaimPart.INSPECTION.needs()).containsExactly(ClaimPart.COVERAGE);
    }

    @Test
    void theOtherPartsNeedNothing() {
        assertThat(ClaimPart.COVERAGE.needs()).isEmpty();
        assertThat(ClaimPart.FRAUD.needs()).isEmpty();
        assertThat(ClaimPart.ASSISTANCE.needs()).isEmpty();
    }
}
