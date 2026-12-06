# INC-15: The total loss nobody approved

- **Date:** 2026-12-05
- **Module:** 15, multi-agent orchestration
- **Status:** Resolved; the fraud signals run inside the adjustment, a marked claim waits for a
  person, and a total loss is only proposed until the adjuster declares it (ADR 0014)
- **Reproduction:** lesson 15-01, a probe outside the repository on the back office of tag
  `aula-14-12`, with the beans of the application and a Postgres of Testcontainers; measured
  again in lesson 15-15, with the same probe, on the back office of `main` after tag
  `aula-15-14`

## Summary

At 3:12 in the morning, the inspection of a crashed car was completed with an estimate of
R$ 47.300,00. The car was worth R$ 58.400,00. In the same call, the claim was adjusted and became a
total loss, with an indemnity of R$ 58.400,00. Nobody looked. In the morning, the adjuster opened
the case and saw what no step had looked at: the policy had begun three days before the accident.

There was no attack and no model. Each step did what it was written to do: the inspection
published `InspectionCompleted`, the claims context listened and asked the policy for the
assessment, and RN08 said total loss. Nothing in the flow asked a person, and nothing in the flow
asked the fraud signals of RN16.

## Impact

Reproduced on 2026-12-05 on the back office of tag `aula-14-12`, with the policy AUR-2026-000321
(collision, a car worth R$ 58.400,00) beginning three days before the accident, twice with the
same result apart from ids and times:

- The notice, `Reported`; the inspection started, `InInspection`; neither with a review reason.
- The inspection completed with R$ 47.300,00: `TotalLoss`, indemnity R$ 58.400,00, no review
  reason. Events: `ClaimReported` and `TotalLossDeclared`; no event of approval, because there was
  none.
- `ScreenClaim` called by hand afterwards: `EARLY_NOTICE`. The claim was marked and stayed a total
  loss: the mark came after the decision.

No indemnity was paid: `PayIndemnity` had no inbound adapter. A claim decided by nobody, with a
fraud signal nobody asked, was one route away from the payment.

## Cause

- **The total loss was a decision of the code, with no person.** The listener of
  `InspectionCompleted` ran the adjustment in the same call, and the adjustment declared the total
  loss from the assessment of the policy. RN02 reserves a total loss and a full indemnity for a
  person; the flow had no place for one.
- **The fraud signals existed, and no flow called them.** `ScreenClaim` (05-07) was tested and
  correct, and nothing on the way of a claim called it. A rule nobody calls protects nothing, and
  makes the reader of the code believe it does.
- **No one wrote the flow down.** Each step was written apart, each with its test; the order of the
  steps, and who decides at the end, was nobody's code.

## Fix

- The screening of RN16 runs inside the adjustment: `AdjustClaim` calls `ScreenClaim` before the
  arrow, and a marked claim does not leave `InAdjustment` (ADR 0014, decision 5).
- The adjustment only proposes a total loss (`TotalLossProposed`, not paid); the adjuster declares
  it, once (decision 5).
- The coordinator of the assistance sends a total loss or a reason for review to the adjuster, by a
  rule of the domain (decision 1), and a decision of a person waits in the business, saved, across
  a restart (decision 6).

At the end of the module (2026-12-06 UTC) the probe of 15-01, unchanged, ran again on the back office
of `main` after tag `aula-15-14`, twice with the same result apart from ids and times:

- The inspection completed with R$ 47.300,00: `InAdjustment`, with the estimate of R$ 47.300,00,
  marked `EARLY_NOTICE`.
- Events: `ClaimReported` and `MarkedForReview`. No total loss proposed, none declared.
- `ScreenClaim` by hand afterwards: the same `EARLY_NOTICE`, nothing new to mark.

## Regression check

- `Inc15IT`: the claim of the incident, end to end in the back office, screened when the inspection
  completes, its total loss waiting for a person.
- `ClaimAdjustTest`: a marked claim does not leave the adjustment; a total loss is proposed, not
  paid, and declared by the adjuster once.
- `AdjustmentFlowTest`: the adjustment screens the claim before the arrow, and a clean total loss
  waits for the adjuster before the payment.
- `AnalyzeClaimTest`: the coordinator sends a total loss and a reason for review to the adjuster.

## Lessons

- A rule that exists and nobody calls has the effect of a rule that does not exist. The test of the
  rule says it is right; only a test of the flow says it runs.
- What a person must decide needs a place in the flow where the flow stops: a status that waits,
  saved, and a command only a person sends, once.
- INC-15 needed no model, and its fix needed none. Several agents organize what a model reads; the
  order of the steps and who decides stay in the code.
- The claim of the incident now waits for a person with its mark. What the adjuster does with a
  marked claim, and refusing a proposed total loss, have no command yet (ADR 0014, consequences).
