# Lab: RestClient and ProblemDetail

Module 02 (optional). The Aurora asks a tow partner when it gets to a car, outside the Aurora domain:

- `TowClient` calls `GET /eta/{plate}` with a `RestClient` and turns the partner's 404 into
  `PlateUnknown`. Its test runs against a real HTTP server on a free port (`FakeTowPartner`, the
  `HttpServer` of the JDK).
- `ArrivalController` answers `GET /tow/arrival/{plate}`, and a plate the partner does not know as a
  `ProblemDetail` (RFC 9457, `application/problem+json`). Its test starts the application on a random
  port and calls it over HTTP.
- In Spring Boot 4, `RestClient.Builder` comes from `spring-boot-starter-restclient`, not from the web
  starter.

```bash
./mvnw -q -ntp verify -pl labs/restclient
```
