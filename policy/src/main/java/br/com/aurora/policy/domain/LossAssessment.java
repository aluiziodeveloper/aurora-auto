package br.com.aurora.policy.domain;

import br.com.aurora.shared.domain.Money;

/**
 * What the policy pays for a repair estimate: the whole reference value in a total loss (RN08, RN09, without the
 * deductible), the estimate minus the deductible in a partial loss (RN05), or nothing when the policy does not cover
 * the event.
 */
public sealed interface LossAssessment {

    record TotalLoss(Money indemnity) implements LossAssessment {}

    record PartialLoss(Money indemnity) implements LossAssessment {}

    record NotCovered() implements LossAssessment {}
}
