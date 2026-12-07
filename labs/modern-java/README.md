# Lab: records, sealed types and pattern matching

Module 02 (optional). A notice that a policyholder sends, outside the Aurora domain:

- `Notice` is a sealed interface with four records: `Collision`, `Theft`, `GlassDamage` and `Flood`.
  The compact constructor of `Collision` refuses a collision with no vehicle.
- `Triage.priorityOf` is a `switch` with record patterns and a guard, and no `default`: a new kind of
  notice stops the build until the switch decides it.

```bash
./mvnw -q -ntp verify -pl labs/modern-java
```
