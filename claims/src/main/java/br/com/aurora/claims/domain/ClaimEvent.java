package br.com.aurora.claims.domain;

import br.com.aurora.shared.domain.Money;
import java.util.Set;

/**
 * Something that happened to a claim and that someone else may care about: the report, the decision and the payment.
 * Sealed, like the status: whoever reacts to events sees every kind there is.
 */
public sealed interface ClaimEvent {

    record ClaimReported(ClaimNotice notice) implements ClaimEvent {}

    record RepairApproved(Money indemnity) implements ClaimEvent {}

    record TotalLossDeclared(Money indemnity) implements ClaimEvent {}

    record IndemnityPaid(Money amount) implements ClaimEvent {}

    record ClaimDenied() implements ClaimEvent {}

    /** RN16: the claim got reasons for a person's review; the claim goes on where it was. */
    record MarkedForReview(Set<ReviewReason> reasons) implements ClaimEvent {

        public MarkedForReview {
            reasons = Set.copyOf(reasons);
        }
    }

    /** RN11: a change after the authorization created a new estimate, which goes back to the adjustment. */
    record EstimateReplaced(RepairEstimateId replaced, RepairEstimateId replacement) implements ClaimEvent {}
}
