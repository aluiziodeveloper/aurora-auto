# INC-04: The car that was a total loss twice

- **Date:** 2026-11-28
- **Module:** 04, Taming the legacy claims service
- **Reproduction:** lesson 04-01, `jshell` in `dev` with the legacy service of tag `aula-04-03`;
  after the fix, `docs/incidents/inc-04/retry.jsh` (through the use cases since lesson 05-05)

## Summary

The night batch decides and pays the claims that wait for a decision. One night it ran past
its time and was restarted over the same claims. The legacy claims service accepted the second
`DECIDE` on a claim already indemnified, turned it back into a total loss, and accepted the
second `PAY`: the reference value of the car, R$ 58,400.00, was paid twice.

## Impact

Reproduced with the values of the lesson: reference value R$ 58,400.00, deductible
R$ 2,500.00, repair estimate R$ 47,300.00 (81% of the car, a total loss).

```
1st run:  status = INDEMNIFIED, paid = 58400.00
retry:    status = TOTAL_LOSS
retry:    status = INDEMNIFIED, paid = 116800.00
payments: [58400.00, 58400.00]
```

No exception and no warning: each call did what its branch said. A total loss paid twice
costs a whole car, and the money is already in the insured's account, who did nothing wrong.

## Cause

- **The status was free text, and no step looked at it.** `process` took the action as text
  and each branch set a new status without asking what the status was. Any arrow was allowed,
  backwards included.
- **The service had no tests.** Nobody knew everything it did, so nobody could change it
  safely: the fix waited for a net (lessons 04-03 and 04-04).
- **The batch is not idempotent.** A restart repeats steps; the service must refuse a step
  out of order, whatever repeats it.

## Fix

- `Claim` (`claims.domain`, lesson 04-09): the aggregate follows the arrows of RN07. Its status
  is `ClaimStatus`, a sealed interface with one record per status, and each step checks where
  the claim is. A step out of order throws `IllegalStateException` and changes nothing.
- The legacy `ClaimRecord` kept its status in a `Claim`, so the batch went through the rule
  without changing how it called the service. Since lesson 05-05 the legacy service is gone:
  the steps of the batch are the use cases `AdjustClaim` and `PayIndemnity`, over the same
  aggregate.
- The decision and the payment are domain events (`TotalLossDeclared`, `IndemnityPaid`,
  lesson 04-11): a refused step publishes nothing.

The reproduction, after the fix, through the use cases (lesson 05-05):

```
1st run:  paid 58400.00, status = Indemnified[indemnity=Money[amount=58400.00]]
retry:    PAY refused: a claim Indemnified cannot be paid
retry:    status = Indemnified[indemnity=Money[amount=58400.00]]
events:   [ClaimReported, TotalLossDeclared, IndemnityPaid]
```

## Regression check

- `ClaimTest.inc04_anIndemnifiedClaimCannotBePaidAgain` and
  `inc04_anIndemnifiedClaimCannotBeDecidedAgain`: the aggregate.
- `AdjustmentFlowTest.inc04_aSecondPaymentIsRefusedAndPublishesNothing`: the use case, as the
  batch calls it since lesson 05-05.
- `ClaimEventsTest.inc04_aRefusedPaymentRecordsNothing`: the events.
- Until lesson 05-05, `ClaimServiceCharacterizationTest.inc04_aSecondDecisionAndPaymentAreRefused`
  held the rule on the legacy service. Until lesson 04-09 it pinned the double payment
  (`116800.00`), and changed on purpose in the pull request that fixed it. It left with the
  legacy service, as ADR 0003 decided; the use case test took its place.

## Lessons

- A status that is text allows every arrow. A sealed type with one record per status allows
  only the ones written down.
- Fix legacy code after the net, not before: the double payment stayed, pinned by a test with
  its name, through three refactorings, and changed only in the pull request that meant it.
- A retry is normal. The rule must hold on the second call, not only on the first.
