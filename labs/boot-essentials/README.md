# Lab: Spring Boot 4 essentials

Module 02 (optional). The settings of a tow partner, outside the Aurora domain:

- `TowProperties` is a record bound from `aurora.tow.*` (`@ConfigurationProperties`, found by
  `@ConfigurationPropertiesScan`). The API key is `@Nullable`: in dev there is none, and NullAway makes
  every use of it check.
- `application.yaml` has the defaults; `application-prod.yaml` changes only the address and the timeout,
  and takes the key from `AURORA_TOW_API_KEY`.
- A placeholder with no value is bound as its own text, and the start goes on. `TowProperties` refuses
  it, so in production the application does not start without the key.

```bash
./mvnw -q -ntp verify -pl labs/boot-essentials
```
