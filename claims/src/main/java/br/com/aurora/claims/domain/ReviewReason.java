package br.com.aurora.claims.domain;

/** Why a claim goes to a person's review. A reason marks the claim; none refuses it (RN06, RN16). */
public enum ReviewReason {
    /** RN06 and RN16: reported after the notice deadline. */
    LATE_NOTICE,
    /** RN16: the event happened right after the coverage started. */
    EARLY_NOTICE,
    /** RN16: the shop's estimate is well above the inspection's. */
    ESTIMATE_ABOVE_INSPECTION,
    /** RN16: the policy had other claims shortly before. */
    REPEATED_CLAIMS
}
