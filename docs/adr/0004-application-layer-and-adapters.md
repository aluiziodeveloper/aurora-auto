# ADR 0004: The application layer and adapters

- **Status:** Accepted
- **Date:** 2026-11-28
- **Module:** 05, Application and adapters

## Context

At the end of module 04 the claims rules lived in the `Claim` aggregate, but the only way in
was the legacy service, an object anyone could call in any order. In INC-05 one notice, sent
three times by an app on a weak network, became three claims and three tows: nothing on the
server knew the three calls were one attempt. The back office also had no application to run
in: no database, no HTTP edge, and the contexts were Maven modules that only the tests put
together.

## Decision

1. **Each context has three kinds of package:** `domain` (plain Java), `application` (the use
   cases and the ports they need, plain Java with JSpecify, no Spring) and
   `adapters.<technology>` (`memory`, `jpa`, `rest`, `spring`, and one per context asked).
   ArchUnit checks the layers on the compiled classes; the `package-info` of an application
   is left out of that rule, because it only carries what Spring Modulith reads.
2. **A context asks another through its own port,** implemented by an adapter on its side that
   calls the other's `application` and translates the answer (`PolicyContextGateway`, an
   anticorruption layer). Two applications never call each other.
3. **RN10 lives in `ReportClaim`:** the client's key is looked up before anything is created; the
   same key with the same notice returns the same claim, and with another notice is refused
   (`IdempotencyKeyReused`). The tow is dispatched after the save, so only the attempt that
   saved dispatches it. Two attempts at the same time are closed by the port: a second claim
   with the same key is refused (`DuplicateIdempotencyKey`), and the use case treats that
   refusal as a repetition.
4. **The legacy service is gone** (decision 8 of ADR 0003). The golden master now runs on the
   use cases, with the same approved file.
5. **`RepairEstimate` is its own aggregate** (RN11): an authorized estimate never changes; a
   revision supersedes it with a new one and records `EstimateReplaced`. **RN16 is
   `FraudSignals`,** a pure function of facts from three contexts; it marks the claim for
   review and never refuses or moves it.
6. **Every port that a fake implements has a contract test** (`ClaimRepositoryContract`), run
   on the fake and on the real adapter. The fake keeps the promises of the database: it stores
   copies and refuses a repeated key. The schema is a Flyway migration; Hibernate only
   validates the entities against it.
7. **The back office is a modular monolith** (`backoffice`), checked by Spring Modulith 2.2.0 at
   build time: `shared` is open, `policy` and `inspection` expose only their `application`,
   and `claims` declares what it uses. The use cases become beans in `adapters.spring`
   configurations; the inspection context tells the end of an inspection with an event, and
   the claims context listens.
8. **The REST edge only translates.** Each refusal of the business is a `ProblemDetail` with its
   own status (400, 404, 409, 422); what is not mapped is a bug and stays a 500. The state
   machine refuses with `ClaimStepRefused`, so a refused step is not mistaken for any other
   `IllegalStateException`. The transaction opens at the edge where a use case writes more than
   one aggregate (the revision of an estimate), not around the notice.
9. **PIT stays out of CI, with a threshold.** It runs on `claims.domain` and
   `claims.application` only, without the ITs, and fails below 90% of mutants killed.

## Measurements

Taken in the module 05 lessons, in the `dev` container (JDK 25.0.4.1).

| What | Result | Lesson, date |
|---|---|---|
| INC-05 reproduced | Three equal notices became claims 1, 2 and 3, and three tows | 05-01, 2026-11-28 |
| The notice day counted in the server's zone | A notice on the 30th day, at 22:30 in Brasília, marked late in UTC | 05-03, 2026-11-28 |
| Three attempts with the same key, before RN10 | Three claims; the key reused for another car was not refused | 05-04, 2026-11-28 |
| Two attempts at the same time, 50 ms in the policy port | Two claims and two tows | 05-04, 2026-11-28 |
| The deductible taken from a total loss, for one run | 206 lines of the golden master differ, the total losses with a deductible | 05-05, 2026-11-28 |
| An authorized estimate changed in place | The authorized 8,000.00 became 9,400.00, refused by nobody | 05-06, 2026-11-28 |
| `Set.copyOf` for the review reasons | Passed locally, failed in CI: the same two reasons in another order | 05-07, 2026-11-28 |
| The contract on the old fake | 2 of 8 tests failed: a change kept without `save`, a repeated key accepted | 05-08, 2026-11-28 |
| The contract on PostgreSQL without the unique constraint | `rn10_aSecondClaimWithTheSameKeyIsRefused` failed | 05-08, 2026-11-28 |
| Spring Modulith with no annotations | 9 violations, all of them uses the design allows | 05-09, 2026-11-28 |
| The back office without the inspection listener | The claim stayed `InInspection`, with no error | 05-09, 2026-11-28 |
| The API without the refusals mapped | 7 of 9 tests failed: 500 for the business refusals, 400 with no body | 05-10, 2026-11-28 |
| The race path of `ReportClaim` inside a transaction | `current transaction is aborted, commands ignored until end of transaction block` | 05-10, 2026-11-28 |
| PIT on all of `claims`, ITs included | 197 s, minions timed out; 125 mutations, 103 killed (82%) | 05-11, 2026-11-28 |
| PIT on `domain` and `application`, without ITs | 18 s; 96 mutations, 83 killed (86%) | 05-11, 2026-11-28 |
| After three tests and the ordered fake of estimates | 86 killed (90%), twice in a row | 05-11, 2026-11-28 |

## Alternatives rejected

- **Fix INC-05 in the app (wait longer, do not repeat):** it fixes one client; the broker portal
  and the agent of module 08 would repeat the mistake, and a lost request would lose a notice.
- **Refuse a second notice with the same plate and date:** two claims on the same day with the
  same car exist; the plate and the date do not tell attempts apart, the key does.
- **Spring annotations on the use cases:** the application would depend on Spring, and every
  test of a use case would need a context. The configurations in `adapters.spring` build the
  same beans.
- **Microservices per context:** a network, a database and a deploy per context, a cost the
  back office does not need yet; Spring Modulith keeps the borders without it.
- **`@Transactional` on every route:** in PostgreSQL a refused statement aborts the whole
  transaction, and the race path of the notice would become a 500.
- **One handler that answers 409 for every `IllegalStateException`:** a corrupted status in the
  database would look like a conflict, and nobody would look into it.
- **PIT in CI now:** of the 10 live mutants, 6 are in `equals`, `hashCode` and an accessor no
  test calls, and 4 need a person to read them (a `List::clear` after pulling events, an
  `equals` filter, two removed saves of estimates); a red build for them would be noise. The
  threshold catches a drop when someone runs it.

## Consequences

- A new client of the notice gets RN10 without doing anything but sending its key.
- A new port with a fake needs a contract test; a fake that is not honest fails it.
- A context that uses an internal type of another fails `ModularityTest` in the build.
- The events between contexts are delivered in the same call: if the adjustment fails, the
  inspection is already saved and the event is not delivered again. Keeping the event before
  delivering it is not decided here.
- The repair estimates are still in memory: their transaction at the edge changes nothing yet,
  and two removed saves of estimates survive PIT. Both close when the estimates get a JPA
  adapter, with its contract test.
- The customers context is not in the back office yet, and the CPF has no API.
