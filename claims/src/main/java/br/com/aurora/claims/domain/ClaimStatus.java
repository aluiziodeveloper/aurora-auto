package br.com.aurora.claims.domain;

import br.com.aurora.shared.domain.Money;

/**
 * Where a claim stands (RN07). Sealed: these ten are all there is, so a {@code switch} over a status needs no
 * {@code default}, and the compiler says so when a new one is added. Each status keeps the amount it needs.
 */
public sealed interface ClaimStatus {

    record Reported() implements ClaimStatus {}

    record InInspection() implements ClaimStatus {}

    record InAdjustment(Money repairEstimate) implements ClaimStatus {}

    record RepairAuthorized(Money indemnity) implements ClaimStatus {}

    record InRepair(Money indemnity) implements ClaimStatus {}

    record Completed(Money indemnity) implements ClaimStatus {}

    /** RN02 (lesson 15-10): the policy assessed a total loss; a person declares it. Nothing is paid until then. */
    record TotalLossProposed(Money indemnity) implements ClaimStatus {}

    record TotalLoss(Money indemnity) implements ClaimStatus {}

    record Indemnified(Money indemnity) implements ClaimStatus {}

    record Denied() implements ClaimStatus {}
}
