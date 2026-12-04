package br.com.aurora.assistance.domain;

/** What the claims context answered when asked to take a claim to inspection (RN07). */
public enum InspectionOutcome {
    SCHEDULED,
    // The claim is past REPORTED: its inspection was asked for already.
    ALREADY_UNDER_WAY
}
