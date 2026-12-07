# Lab: the final self-assessment of module 02

Module 02 (optional). Three exercises on the damage report of a car, outside the Aurora domain. The tests
are the statements; the code under `src/main` is one possible answer:

1. `TriageTest`: a sealed `Damage` with three records, and `Triage.severity` as a `switch` with no
   `default` and a guard on the collision estimate.
2. `ReportTest`: `Report` keeps its own copy of the damages, gives the worst one as an `Optional`, and
   has a note that may be missing (`@Nullable`, checked by NullAway).
3. `QuotesTest`: a hundred partners of 200 ms each, asked at the same time on virtual threads, in well
   under 2 s.

```bash
./mvnw -q -ntp verify -pl labs/final-check
```
