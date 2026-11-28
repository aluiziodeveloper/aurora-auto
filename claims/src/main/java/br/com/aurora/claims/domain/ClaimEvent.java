package br.com.aurora.claims.domain;

import br.com.aurora.shared.domain.Money;

/**
 * Something that happened to a claim and that someone else may care about: the decision and the payment. Sealed, like
 * the status: whoever reacts to events sees every kind there is.
 */
public sealed interface ClaimEvent {

    record RepairApproved(Money indemnity) implements ClaimEvent {}

    record TotalLossDeclared(Money indemnity) implements ClaimEvent {}

    record IndemnityPaid(Money amount) implements ClaimEvent {}

    record ClaimDenied() implements ClaimEvent {}
}
