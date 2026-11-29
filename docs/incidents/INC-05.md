# INC-05: The tow called three times

- **Date:** 2026-11-28
- **Module:** 05, Application and adapters
- **Reproduction:** lesson 05-01, `jshell` in `dev` with the legacy service of tag `aula-04-12`;
  after the fix, `docs/incidents/inc-05/retry.jsh`

## Summary

An insured hit their car on a road with a weak signal and reported the claim once in the app,
marking that the car did not run. The app waited 10 seconds for the answer, got none and sent
the notice again, twice. The three requests reached the server; the answers were lost on the
way back. The server created three claims for the same event, and the roadside integration,
which dispatches a tow for every new claim of a car that does not run, sent three tow trucks
to the same place.

## Impact

Reproduced with the legacy service of tag `aula-04-12`, the tow integration as a list in the
script:

```
attempt 1: claim 1, status = REPORTED
attempt 2: claim 2, status = REPORTED
attempt 3: claim 3, status = REPORTED
claims for the same event: 3
tows dispatched for claims: [1, 2, 3]
```

No exception and no warning: for the service, they were three valid notices. Two extra claims
for the adjusters to find and cancel, and two extra tows paid to the partner, with a confused
insured on the road.

## Cause

- **Nothing on the server told one attempt from another.** The notice had no key, and the same
  policy, plate and date do not tell a repetition from a second claim on the same day.
- **The tow integration came in a small change with no test that repeated the notice.**
- **The client cannot tell a lost request from a lost answer or a slow server;** repeating is
  the only safe thing it can do, so the server must make the repetition safe.

## Fix

- `ReportClaim` (`claims.application`, lesson 05-04): the client sends an idempotency key, made
  before the first attempt and repeated in every attempt of the same notice (RN10). The key is
  looked up before anything is created: the same key with the same notice returns the claim
  that exists, and the same key with another notice is refused (`IdempotencyKeyReused`).
- The tow is dispatched by the use case after the claim is saved, so a repetition dispatches
  nothing.
- Two attempts at the same time (lesson 05-08): the port refuses a second claim with the same
  key (`DuplicateIdempotencyKey`), in the fake and in PostgreSQL by the unique constraint
  `uk_claim_idempotency_key`; the use case treats that refusal as a repetition.
- The REST edge (lesson 05-10) takes the key in the `Idempotency-Key` header and answers a
  repetition with the same `Location`.

The reproduction, after the fix:

```
attempt 1: claim fa95ca8e-79ae-4928-b627-6549ed571f6e, status = Reported[]
attempt 2: claim fa95ca8e-79ae-4928-b627-6549ed571f6e, status = Reported[]
attempt 3: claim fa95ca8e-79ae-4928-b627-6549ed571f6e, status = Reported[]
claims for the same event: 1
tows dispatched: 1
another notice, same key: The idempotency key 3f6c1b2a-9d4e-4f70-8a15-c2d3e4f5a6b7 was used for another notice
```

The claim id is a random UUID, so it changes from run to run; the three attempts always get the
same one.

## Regression check

- `ReportClaimIdempotencyTest.inc05_threeAttemptsWithTheSameKeyReportOneClaimAndSendOneTow`: the
  use case, as the app calls it.
- `ReportClaimRaceTest.rn10_twoAttemptsAtTheSameTimeReportOneClaimAndSendOneTow`: two attempts at
  the same time, one claim and one tow.
- `ClaimRepositoryContract.rn10_aSecondClaimWithTheSameKeyIsRefused`, on the fake
  (`InMemoryClaimRepositoryTest`) and on PostgreSQL (`JpaClaimRepositoryIT`).
- `ClaimsApiIT.rn10_theSameKeyGetsTheSameClaim` and `rn10_theSameKeyWithAnotherNoticeIsRefused`:
  the API.

## Lessons

- A retry is normal on a network. The server is the only one that knows what it already did, so
  the rule that makes a retry safe lives there, in the place every notice goes through.
- A check before a write is not enough when two writes race: the database has to refuse the
  second one, and the code has to know what that refusal means.
- An integration with a cost per call (a tow truck) needs a test that repeats the call.
