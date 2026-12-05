package br.com.aurora.assistance.domain;

import java.util.Set;

/** The parts of the analysis of a claim, in the order of the flow (lesson 15-03; D110). */
public enum ClaimPart {
    COVERAGE,
    INSPECTION,
    FRAUD,
    ASSISTANCE;

    /**
     * The parts whose findings this one needs: the coordinator asks it after them, and the parts that need nothing at
     * the same time (lesson 15-06; D114). The inspection compares the estimate with the value of the car, which is in
     * the coverage (lesson 15-02); fraud and assistance read the claim.
     */
    public Set<ClaimPart> needs() {
        return switch (this) {
            case INSPECTION -> Set.of(COVERAGE);
            case COVERAGE, FRAUD, ASSISTANCE -> Set.of();
        };
    }
}
