# Lab: immutable values, Optional and collections

Module 02 (optional). A repair estimate, outside the Aurora domain:

- `Estimate` keeps a copy of the items it is given (`List.copyOf`): a change to the original list does
  not reach it, its list refuses changes, and a null item is refused.
- `withItem` gives a new estimate and leaves the old one as it was.
- `itemFor` answers with an `Optional`: a part that is not in the estimate is an empty answer, not a
  null and not an exception.

```bash
./mvnw -q -ntp verify -pl labs/immutability
```
