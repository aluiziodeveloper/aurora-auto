# ADR 0017: Production readiness

- **Status:** Accepted
- **Date:** 2026-12-07
- **Module:** 18, production
- **Extends:** ADR 0001, with the images of the applications and the file of the whole system;
  ADR 0005, with a deadline and a standby model for each call to the model; ADR 0011, with the
  partners behind a gateway

## Context

Module 18 opened with INC-18. On the Aurora of tag `aula-17-09`, a server of the model that took
each request and answered nothing held every conversation: with the server holding 120 s, each turn
ended in 241,4 s; with 300 s, in 601,5 s, all with the hand-off to a person. The retry of lesson
06-04 sent each call twice, to the same server. Nothing in the log spoke of the model, no module
had health, and the only case the Aurora handled was the model out of the air, the closed port.

And the Aurora had never left the `dev` container. No application had an image; the addresses had
`localhost` defaults that production would take with no warning; a prompt or a tool could change
with nothing to say which one was running; the assistance needed a route to every partner. The
module had to answer four questions:

- What runs in production, and how is it the same thing that was tested?
- How does an application say what it needs, and when it is up, ready and leaving?
- How long does the Aurora wait for the model, and what does it do when the time runs out?
- Who reaches the partners, and what is checked when the system is standing?

## Decision

1. **One image for every application, from the jar the `dev` container builds.**
   `docker/app.Dockerfile` splits the executable jar in layers, copies them with no `--chown` (the
   files belong to root and are only read) and runs as `USER 10001:10001`, a number with no
   account, on `eclipse-temurin:25-jre` pinned by its digest. The jar carries
   `project.build.outputTimestamp`, and `scripts/build-image.sh` builds with the time of the last
   commit as `SOURCE_DATE_EPOCH`: the same commit gives the same image (D143).
2. **An application refuses to start while a setting is missing, and names them all.** The module
   `settings` (`RequiredSettings`, an `EnvironmentPostProcessor`) reads every `${NAME}` with no
   default in the configuration files and stops the start with one failure for all of them. The
   profile `prod` of the assistance and of the gateway has every address with no default (D144).
3. **Health is for whoever operates; liveness and readiness are the application's own.** The
   assistance has a web server on 8084 and the actuator: `/actuator/health` with the component
   `model` (`OllamaModelHealth`, the list of models in 2 s), and the groups `liveness` and
   `readiness` with the state of the application only. The model stays out of readiness: it is
   shared, and without it the assistance still hands the policyholder to a person. Graceful
   shutdown is the default of Spring Boot, kept by a test (D145).
4. **Each call to the model has a deadline, chosen from the history, and a standby model behind
   it.** `aurora.assistance.model.deadline` is 60 s: of 3.491 calls of the course, 1,5% took longer.
   The retry does not repeat a call that ran out of time. `StandbyChatModel` sends a failed call to
   a smaller model on another server, and the next calls go straight to it for 5 min, a minimal
   circuit breaker. In production the standby is required. Streaming has neither (D146).
5. **A published prompt version never changes, and the definition of a tool is a contract.** Each
   module with prompts keeps `prompts/prompts.sha256` (`PromptVersionsTest`); the hash of each tool
   of the servers of the Aurora is in `aurora-tools.sha256` (`AuroraToolContractTest`), in
   `assistance/src/main`, where a change runs the job `Evals`. `/actuator/info` shows the model,
   the standby, the prompt of each agent and the contract (`VersionsInfo`) (D147).
6. **One way out to the partners: a gateway, with the accreditation in it.** `partner-gateway`
   (Spring Cloud Gateway on Web MVC, port 8090) has one route for each accredited partner and lets
   through `tools/list` and the accredited `tools/call`, by the mirrored headers of the MCP spec
   2026-07-28; a partner out of the list gets 404, a tool out of it 403, an older version 400. The
   hash of each approved tool stays in the assistance, and a refusal of the gateway is no estimate
   (D148).
7. **Readiness is checked against the code and against the system standing, not remembered.** The
   go-live checklist of lesson 18-08 is a script that reads the repository and marks each item done
   or open, with the lesson that owns it (D149). `compose.system.yaml` runs the seven applications
   from their images, in production, with nothing published, the secrets from a `.env` out of Git
   (`scripts/system-env.sh`) and only the gateway on the partner networks; `SystemComposeTest`
   keeps these rules. The deploy is checked standing: the tools the running servers publish against
   the contract, who reaches whom, a partner that falls (D150).

## Measurements

Taken in the module 18 lessons, in the `dev` container of the compose of the Aurora, on the images
of the applications and in the CI (Spring Boot 4.2, Spring AI 2.1.0, Java 25); the model is
`qwen3:8b` of the Ollama of the compose, and the standby `qwen3:4b-instruct`.

| What | Result | Lesson, date |
|---|---|---|
| INC-18 on the assistance of tag `aula-17-09`: the model takes each call and holds it, eight policyholders at the same time | 120 s held: each turn 241,4 s; 300 s: 601,5 s; all with the hand-off; 16 calls to the model, two per turn; "Retry count" 1 to 8, one counter for every conversation; nothing in the log about the model; the closed port (`ModelUnavailableIT`) handed off in seconds | 18-01, 2026-12-07 |
| The image | `uid=10001`; `touch application.jar`: Permission denied; two builds with the script and `--no-cache`, the same id; 492 MB, of which 337 MB the JRE | 18-02, 2026-12-07 |
| The settings | Before: three starts to find two variables, and the third started with `localhost` and no warning; after: one failure with the 14 of `prod`, in text, before the structured log; with them, started in 2,85 s | 18-03, 2026-12-07 |
| Health, on the image | The model held (as INC-18): health 503 in 2,15 s with the reason, liveness and readiness 200; `docker stop` 0,81 s with the collector up, 6,2 s without it; during the shutdown, readiness refuses traffic | 18-04, 2026-12-07 |
| INC-18 with the deadline and the standby | No standby: 77,0 s (601,5 s before), 8 calls; standby with no breaker: 3 answered and 5 handed off, 11 calls to the held model; with the breaker: 8 of 8 by the standby, 111,8 to 138,6 s, the right answer, 16 calls in the queue of the standby (`n_slots = 1`) | 18-05, 2026-12-07 |
| Versions | The 19 prompt versions had one commit each; one word changed in a description or in a prompt fails the test with the entry; the job `Evals` did not run for `claims` nor `inspection`, where two tools live | 18-06, 2026-12-07 |
| The gateway | On the default network the shop does not resolve; through the gateway, the accredited tool reaches the shop, the others 403, the unaccredited shop 404, version 2025-11-25 400; a refusal reached the caller as an exception, until it became no estimate | 18-07, 2026-12-07 |
| The go-live checklist, at tag `aula-18-07` | 19 items done and 13 open, read from the repository | 18-08, 2026-12-07 |
| The whole system from the images | The image of the back office failed (no main manifest); at the first start, the authorization server stopped on a variable read in the code, out of the reach of `settings`, and the back office on Flyway, in the schema of the other applications; the claims server published 0 tools with health green (no profile `writes`, RN12); fixed, the 4 tools equal to the contract; uid 10001 in the seven, 0 ports published; the assistance does not resolve the shop (A2A); a partner stopped: the listing failed in 20 s (the deadline of the MCP client), and the first call through the gateway took 72,2 s to become a 500; the checklist again: 21 done, 11 open | 18-09, 2026-12-07 |
| INC-18 again, on `main` after tag `aula-18-09`, the standby on its own server (`ollama-standby`) | First run, the standby just started: 3 of 8 by the standby, 5 handed off at 120,9 s (the last four in its queue cut at 60 s); second run: 8 of 8 by the standby, 111,6 to 138,2 s, the right answer | 18-10, 2026-12-07 |

## Alternatives rejected

- **The JDK in the image, or buildpacks.** A compiler in production, 415 MB; another base image,
  fetched from outside (lesson 18-02).
- **A user by name.** `runAsNonRoot` of Kubernetes checks only a number (lesson 18-02).
- **`@ConfigurationProperties` with `@Validated` for the settings.** It fails at the first bean,
  one class at a time, not by environment (lesson 18-03).
- **A prompt in the health check, or the model in readiness.** 54 s with a cold model; and a shared
  model would take every instance out at once (lesson 18-04).
- **The standby at the port `AssistantModel`.** It would repeat the tools and the advisors of each
  agent (lesson 18-05).
- **An external provider as the standby.** A business decision, with data leaving the Aurora
  (lesson 18-05).
- **A version number in the name of a tool.** It changes only when someone remembers; the hash
  changes with any comma (lesson 18-06).
- **The hash of a tool checked at the gateway.** It would read the body of every answer, streams
  too (lesson 18-07).
- **A spreadsheet as the checklist.** It keeps what someone remembered (lesson 18-08).
- **The whole system in `compose.yaml`.** A required secret makes compose refuse every command
  without the `.env`, the `dev` container too (lesson 18-09).

## Consequences

- **INC-18 is answered by the deadline, the breaker and the standby, inside the capacity of the
  standby.** The standby takes one call at a time: eight policyholders at once wait up to 139 s,
  and a standby just started handed five of eight to a person (lesson 18-10).
- **The standby was never evaluated.** No run of `AgentEvalIT` uses it: whether the smaller model
  picks the right tools is not known.
- **Streaming has no deadline and no standby.**
- **The gateway has no deadline to the partner.** A partner that falls costs a turn up to the 20 s
  of the MCP client; at the gateway, the first call after the fall took 72,2 s, by the network
  (lesson 18-09).
- **A2A with the shop has no way in the system standing.** The negotiation of lesson 15-14 goes
  straight to the shop, and only the gateway is on its network.
- **Only the assistance has health.** The back office, the authorization server, the MCP servers
  and the gateway have no actuator; a server that holds is seen by nothing from outside.
- **`settings` sees only the configuration files.** A setting read in the code, as
  `AURORA_AUTH_POLICY_NUMBER`, fails at the bean that reads it, alone.
- **The database of the system is the one of `compose.yaml`,** with the password of the `dev`
  container, and the back office in a schema of its own; no TLS in the compose.
- **The API of the back office has no authentication (T06),** accepted while nothing outside the
  default network of the system reaches it.
- **The job `Evals` stays out of the required checks** (ADR 0016), and the 429 of Maven Central is
  still a cause.
- **One machine.** The system runs on one compose; replicas, a cluster and a real channel for the
  policyholder are out of this course.
