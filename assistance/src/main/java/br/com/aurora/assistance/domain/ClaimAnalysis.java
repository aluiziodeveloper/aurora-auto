package br.com.aurora.assistance.domain;

import java.util.List;

/** The analysis of a claim: what each part found, in the order of the flow, and where the claim goes next. */
public record ClaimAnalysis(ClaimCase claim, List<Finding> findings, NextStep next) {

    public ClaimAnalysis {
        findings = List.copyOf(findings);
    }

    public enum NextStep {
        // A person decides: RN02 for a total loss, RN16 for a claim with a fraud signal.
        ADJUSTER,
        FOLLOWS;

        // The rule is the code's, read from the claim; no specialist and no model chooses it (D110).
        public static NextStep of(ClaimCase claim) {
            return claim.status().equals("TotalLoss") || !claim.reviewReasons().isEmpty() ? ADJUSTER : FOLLOWS;
        }
    }
}
