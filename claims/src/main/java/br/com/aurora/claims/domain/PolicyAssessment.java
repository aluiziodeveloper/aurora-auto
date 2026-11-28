package br.com.aurora.claims.domain;

import br.com.aurora.shared.domain.Money;

/** What the policy says the claim is worth, in the words of the claims context: the outcome of the adjustment. */
public sealed interface PolicyAssessment {

    record TotalLossIndemnity(Money indemnity) implements PolicyAssessment {}

    record RepairIndemnity(Money indemnity) implements PolicyAssessment {}

    record NotCovered() implements PolicyAssessment {}
}
