package br.com.aurora.claims.legacy;

import java.time.LocalDate;

/** What the insured told when reporting the claim: which policy, which car, when it happened and when it was told. */
public record ClaimNotice(String policyNumber, String plate, LocalDate eventDate, LocalDate noticeDate) {}
