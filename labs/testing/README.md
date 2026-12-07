# Lab: JUnit, AssertJ and parameterized tests

Module 02 (optional). The format of a Brazilian car plate, outside the Aurora domain:

- `Plates.normalize` accepts the Mercosul plate and the old format, cleans what a person types (case,
  hyphen, spaces) and refuses the rest with an `IllegalArgumentException`.
- `PlatesTest` has three parameterized tests: `@ValueSource` for the plates in format, `@CsvSource` for
  the typed text and the plate it becomes, and `@EmptySource` with `@ValueSource` for the refusals. Each
  value is a run of its own in the report; the assertions are AssertJ's.

```bash
./mvnw -q -ntp verify -pl labs/testing
```
