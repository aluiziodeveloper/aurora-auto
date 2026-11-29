# ADR 0003: Taming the legacy claims service

- **Status:** Accepted
- **Date:** 2026-11-28
- **Module:** 04, Taming the legacy claims service

## Context

The claims service came from another system: one mutable bean with a getter and a setter per
field, the status and the action as text, a `process` method with a chain of `if` and `else`,
and an indemnity calculation four levels deep. It had no tests. In INC-04 a restarted night
batch decided and paid a total loss again, because no step looked at the status. Its border
of total loss was `>` 75%, while RN08 says a repair that reaches 75% is a total loss. The
service had to be fixed without breaking what its callers rely on, and nobody knew all of it.

## Decision

1. **The legacy enters as it was,** in `claims.legacy`, outside any `domain` package, without
   `@NullMarked`, in a `chore` pull request with no change to its code. ArchUnit does not
   apply to it; it may use the domain of `claims` and of `policy` until module 05 replaces it
   with use cases and ports.
2. **The net comes before any change.** Characterization tests pin what the service does,
   right or wrong; a test that pins a wrong behavior says so in its name (`inc04_...`). A
   golden master pins the indemnity calculation: 480 cases from a grid of borders (4 reference
   values, 5 deductibles one of them absent, 12 estimate percentages with 74, 75 and 76, 2
   statuses) and 500 random cases from the fixed seed `20261128`. Its output is approved by a
   person with `cp`, and a difference lists only the lines that changed.
3. **The refactoring follows object calisthenics, in three pull requests:** one level of
   indentation and no `else`; enums for the status, the loss type and the action, and a
   first-class collection for the payments; tell, don't ask, with full names and small types
   (`ClaimNotice`, `IndemnityTerms`). The approved file did not change in any of them. Rule 8
   (two instance variables) is not followed: the record keeps eight, and splitting it further
   bought nothing. `ClaimRecord.getNotice` stays, although no code here reads it: `find` is
   public and returns the record to callers outside the net.
4. **`Claim` is the aggregate of RN07,** in `claims.domain`. `ClaimStatus` is a sealed
   interface with one record per status, each keeping the `Money` it needs. Each step checks
   the status and refuses a step out of order with `IllegalStateException`, changing nothing.
   A `switch` over `ClaimStatus` has no `default`: a new status does not compile until every
   switch handles it. The legacy record keeps its status in a `Claim`.
5. **RN08 is `TotalLossPolicy`,** in `policy.domain`, because the 75% is a clause of the
   general conditions, like the deductible. The comparison is `>=` and is made on the exact
   product, without rounding the limit to the cent. The legacy delegates to it; the approved
   golden master changed in 20 lines, all at exactly 75%, in the pull request of the rule.
6. **The aggregate records domain events** (`RepairApproved`, `TotalLossDeclared`,
   `IndemnityPaid`, `ClaimDenied`), sealed as well. The service pulls them after saving and
   hands them to a `Consumer<ClaimEvent>`; the batch's constructor keeps working and publishes
   nowhere. The events carry no time: the domain has no clock, and module 05 stamps them.
7. **Mutation testing with PIT 1.30.2** runs on the claims context with the `mutation` profile,
   by hand. It is not in CI yet: a surviving mutant needs a person to decide whether it is a
   gap or an equivalent change.
8. **The golden master and the characterization tests stay until module 05,** when the legacy
   service becomes use cases with their own tests. Then they are removed, in the same pull
   request, with a reference to this record.

## Measurements

Taken in the module 04 lessons, in the `dev` container (JDK 25.0.4.1).

| What | Result | Lesson, date |
|---|---|---|
| INC-04 reproduced | `payments: [58400.00, 58400.00]`, total paid `116800.00` | 04-01, 2026-11-28 |
| First characterization guess | Total loss with the deductible: `expected: 55900.00 but was: 58400.00` (RN05 holds) | 04-03, 2026-11-28 |
| `>` changed to `>=` in the legacy for one run | 20 lines of the golden master differ, all at exactly 75%; none of the 500 random cases | 04-04, 2026-11-28 |
| Flattened deductible without the floor at zero | 40 lines differ, 30 from the grid and 10 random, all with a negative indemnity | 04-06, 2026-11-28 |
| Status as an enum | Two characterization tests fail only by type (`expected: "TOTAL_LOSS" but was: TOTAL_LOSS`); the golden master passes | 04-07, 2026-11-28 |
| Tell, don't ask | Service from 117 to 61 lines; record from 24 getters and setters to 5 getters; `[UnusedVariable] The field 'notice' is never read.` | 04-08, 2026-11-28 |
| Legacy wired to `Claim` | The golden master estimated before the inspection: `a claim Reported cannot receive an estimate` | 04-09, 2026-11-28 |
| `TotalLossPolicy` with the legacy `>` | The 75% example failed, and jqwik, at try 42, found a car worth `0.00` that was never a total loss | 04-10, 2026-11-28 |
| PIT on `claims.domain` | 10 mutations, 10 killed | 04-11, 2026-11-28 |
| PIT on all of `claims` | 64 mutations, 53 killed (83%); a removed `dao.save` survived. After four tests, 62 killed (97%) | 04-11, 2026-11-28 |

## Alternatives rejected

- **Rewrite the service from scratch:** nobody knew all it did; the first reading of the
  golden master already found a rule different from RN08.
- **An `if` in `PAY`:** it fixes one arrow and leaves every other one open, in a method
  nobody had tested.
- **Fix the 75% border while writing the golden master:** the net and the fix in one pull
  request; a reviewer could not tell which line changed for which reason.
- **An approval testing library:** one approved file and a `cp` do the same here, without a
  dependency.
- **An enum with a `switch` for the claim status:** a `switch` statement over an enum compiles
  without a missing case (Error Prone only warns), and an enum constant cannot keep the amount
  of its status.
- **PIT in CI now:** without a threshold and a reading of each survivor, a red build would be
  noise; module 05 revisits it with the use cases.

## Consequences

- Every step of a claim goes through `Claim`; a retry of the batch is refused, not repeated.
- The batch keeps calling `process` with the action as text; its contract did not change,
  except that a step out of order now throws.
- A change to the indemnity calculation shows in the approved file, line by line, in its pull
  request.
- A new status needs a record in `ClaimStatus`, and the build points at every `switch` to
  update.
- Changing the 75% share of the general conditions needs a new ADR, like the rounding mode.

## Follow-up

- **2026-11-28, lesson 05-05:** decision 8 carried out. The golden master was pointed at the use
  cases first (`AdjustmentGoldenMasterTest`, the same 980 cases and the same approved file) and
  passed; then the legacy package and its characterization tests were removed in the same pull
  request. The approved file stays, read by the new test.
- **2026-11-28, lesson 05-11:** decision 7 revisited in [ADR 0004](0004-application-layer-and-adapters.md),
  decision 9: PIT still out of CI, now with a threshold of 90% on the domain and application of
  claims.
