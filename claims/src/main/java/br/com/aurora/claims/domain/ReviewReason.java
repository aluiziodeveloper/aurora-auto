package br.com.aurora.claims.domain;

/** Why a claim goes to review. A reason marks the claim; it never refuses it. */
public enum ReviewReason {
    /** RN06: reported after the notice deadline. */
    LATE_NOTICE
}
