# Aurora Auto

[![CI](https://github.com/aluiziodeveloper/aurora-auto/actions/workflows/ci.yml/badge.svg)](https://github.com/aluiziodeveloper/aurora-auto/actions/workflows/ci.yml)

Claims assistance with agents for Aurora Seguros, a fictional car insurer. The domain is written
with DDD and TDD in Java 25; the language model sits at the edge, behind a port, and runs locally
with Ollama. Built with Spring Boot 4.2 and Spring AI 2.1.

## Requirements

- Docker with Compose. JDK 25 and Maven run inside the `dev` container; nothing else is installed on your machine.
- Git on the host.

## Getting started

```bash
docker compose up -d --build dev
docker compose exec dev ./mvnw -q -ntp verify
```

The container runs as a user with UID and GID 1000, so the files it creates in the project
belong to you. If your user has other IDs (`id -u`, `id -g`), build with them:

```bash
DEV_UID=$(id -u) DEV_GID=$(id -g) docker compose build dev
```

## Checks

`verify` compiles with Error Prone and NullAway, runs the tests and checks the formatting.
CI runs the same checks on every pull request, in the same image as the `dev` container.
Code in a `@NullMarked` package must declare `@Nullable` wherever null is allowed.
The `architecture-tests` module checks, with [ArchUnit](https://www.archunit.org/), that every
`domain` package is plain Java (no Spring, no JPA, no Spring AI) and that a context's domain
uses no other context's domain, except the shared kernel. The `application` packages (use cases
and ports) are plain Java too, know no adapter, and never call another context's application:
a context asks another through a port of its own.

```bash
docker compose exec dev ./mvnw -q -ntp spotless:apply   # formats the code
docker compose exec dev ./mvnw -q -ntp verify           # compiles, tests and checks everything
```

Integration tests (`*IT.java`) start their own containers with
[Testcontainers](https://testcontainers.com/), so they stay out of the fast `verify` and run
with the `integration` profile. CI runs them in the `Integration` job.

```bash
docker compose exec dev ./mvnw -q -ntp -Pintegration verify   # unit and integration tests
docker compose exec dev ./mvnw -q -ntp -Pevals -pl assistance -am verify   # the agent evaluation, minutes
```

Mutation testing with [PIT](https://pitest.org/) runs on the claims context with the
`mutation` profile. It changes the compiled code in small ways and reruns the tests: a change
that no test notices is a gap in the net. The report goes to `claims/target/pit-reports/`.

```bash
docker compose exec dev ./mvnw -q -ntp verify -pl claims -am -Pmutation   # mutation testing
```

The `dev` container reaches the host's Docker through `/var/run/docker.sock`, with the
socket's group added to its user. That group is `999` by default; if yours is another
(`stat -c %g /var/run/docker.sock`), recreate `dev` with it:

```bash
DOCKER_GID=$(stat -c %g /var/run/docker.sock) docker compose up -d dev
```

To keep it, write `DOCKER_GID=<group>` in a `.env` file next to `compose.yaml` (Git ignores it).

Whoever reaches that socket controls the host's Docker. Each test container publishes a
random port on the host while it runs, and Testcontainers removes it when the tests end.

## Local services

PostgreSQL 18 with pgvector and Ollama run next to the `dev` container, with no published
ports: from `dev`, they are `postgres:5432` (database, user and password `aurora`) and
`http://ollama:11434`. The chat model is `qwen3:8b`.

```bash
docker compose up -d postgres ollama
docker compose exec ollama ollama pull qwen3:8b
```

Ollama gets `OLLAMA_CPUS` CPUs (4 by default). It sizes its thread pool from the host CPUs,
not from that limit, so every request sends `num_thread` with the same number; `dev` has it
in `AURORA_OLLAMA_NUM_THREAD`.

## Observability

The OpenTelemetry Collector, Tempo, Prometheus and Grafana run with the `observability`
profile. The applications send traces and metrics to the collector, which sends the traces to
Tempo and the metrics to Prometheus. Grafana reads both, on `http://localhost:3000` (user and
password `admin`), the only port the compose publishes, and only on `127.0.0.1`; set
`GRAFANA_PORT` if 3000 is taken. The traces and the metrics live while the containers live.

```bash
docker compose --profile observability up -d
```

`dev` knows the collector (`AURORA_OTLP_URL`) but leaves the export off, because the tests run
there. A run that exports turns it on: `docker compose exec -e AURORA_OTLP_EXPORT=true dev ...`.

The cost of the assistant (RN14): `aurora.turn.tokens` measures each turn, the rounds of the tool
loop added up, with the tag `type` (`input` or `output`); `aurora.token.budget.spent` counts the
conversations whose turn spent the token budget. No metric names a conversation: the log line of
the budget does, and the `TOKENS` events of its session keep what each turn spent.

## Images

Each application of the Aurora has an image built from one Dockerfile, `docker/app.Dockerfile`:
the jar split in layers, on a JRE pinned by its digest, run as user `10001`, which can read the
application and not change it. The jar is built in `dev` first; the same commit gives the same jar
(`project.build.outputTimestamp`) and the same image (`SOURCE_DATE_EPOCH`, the time of the commit).
`ContainerImageTest` checks all of it in the build.

```bash
docker compose exec dev ./mvnw -q -ntp -pl assistance -am package -DskipTests
scripts/build-image.sh assistance   # aurora/assistance:0.0.1-SNAPSHOT
```

## Settings

The image is the same everywhere; what changes between environments comes from the environment.
A setting with no default in a configuration file, such as `${AURORA_AUTH_ISSUER}`, must be given,
and not empty: the `settings` module checks every one before the application starts and names all
the missing ones in a single failure, each with the key that asks for it. The defaults of
`application.yaml` are the dev container and the compose. In production, `SPRING_PROFILES_ACTIVE=prod`
takes them away (`application-prod.yaml` of the assistance): every address, the database and the
collector of the traces come from the environment.

```bash
docker run --rm --network aurora-auto_default -e SPRING_PROFILES_ACTIVE=prod aurora/assistance:0.0.1-SNAPSHOT
# APPLICATION FAILED TO START ... The environment does not give 14 settings with no default: ...
```

## Health

The assistance answers its health on port 8084 (lesson 18-04). `/actuator/health/liveness` says the
process is alive and `/actuator/health/readiness` that it takes work; on SIGTERM it stops being
ready, answers the requests in flight and closes (Spring Boot's graceful shutdown, kept by
`GracefulShutdownTest`). `/actuator/health` shows each component for the person on call, among them
`model`: the Ollama lists the chat and the embedding models within 2 s, or the model is down. The
model is not in the readiness: without it the assistance still hands the policyholder off to a
person, and a shared model would take every instance out at once.

```bash
docker compose exec dev curl -s http://<container of the assistance>:8084/actuator/health
```

## Model deadline and standby

Each call to the Ollama has a deadline, `aurora.assistance.model.deadline` (60 s), and a call past
it is not made again: a model that held a call holds the next one (lesson 18-05). With
`AURORA_STANDBY_OLLAMA_URL`, a call the model fails goes to the standby model on another server
(`AURORA_STANDBY_MODEL`, `qwen3:4b-instruct` by default), for every agent of the assistance; with
none, the policyholder is handed off to a person. In production the standby is required. Streaming
has no standby.

## Versions of tools and prompts

A version of a prompt, once in `main`, is not edited: a change is a new file (`assistant-system-v9.st`),
chosen in `application.yaml` and measured before. Each module with prompts (`assistance`,
`knowledge`, `inspection`) keeps `prompts/prompts.sha256`, the hash of each version, and
`PromptVersionsTest` fails on an edited one or one with no line (lesson 18-06). The tools
of the servers of the Aurora, as the model reads them, are in `aurora-tools.sha256`, one hash of
each definition, as for a partner; `AuroraToolContractTest` compares them with the servers, and a
change of the file runs the Evals job. A failure of either test prints the new lines. What is
running, the model, the prompt of each agent and the contract of the tools, is in `/actuator/info`.

```bash
(cd assistance/src/main/resources/prompts && sha256sum -c prompts.sha256)
docker compose exec dev curl -s http://<container of the assistance>:8084/actuator/info
```

## Partner gateway

`partner-gateway` (port 8090) is the only way out of the Aurora to its partners (lesson 18-07): the
assistance asks `http://partner-gateway:8090/<partner>`, and the gateway, on the partner networks,
passes the request on. Each partner is accredited in its `application.yaml`, with where it is and
the tools of its catalog the Aurora calls, by name: a partner out of the list has no route (404), a
tool out of it stops there (403), and an MCP version older than 2026-07-28, whose servers do not
check the headers `Mcp-Method` and `Mcp-Name` against the body, gets 400. The hash of each approved
tool stays in the assistance; a refusal of the gateway is no estimate, with the reason in the log.

```bash
scripts/build-image.sh partner-gateway
```

## The whole system

`compose.system.yaml` runs every application of the Aurora from its image, in production (lesson
18-09): the authorization server, the three MCP servers, the back office, the gateway and the
assistance, with a standby Ollama, the partners and the collector of `compose.yaml`. Nothing is
published; only the gateway is on the partner networks. The secrets come from a `.env` out of Git,
and compose refuses to start without it. The claims server runs with the profile `writes`: without
it, `authorizeRepair` does not exist (RN12), and the health of the assistance does not say so.
`SystemComposeTest` keeps these rules.

```bash
docker compose exec dev ./mvnw -q -ntp package -DskipTests
for m in assistance authorization-server policy-server claims-server inspection-server backoffice partner-gateway; do
  scripts/build-image.sh "$m"
done
scripts/system-env.sh
docker compose -f compose.yaml -f compose.system.yaml --profile system up -d
docker compose exec dev curl -s http://assistance:8084/actuator/health
```

## Workflow

`main` is protected by the ruleset in `.github/ruleset-main.json`: no direct pushes, changes
only through pull requests, squash merge only, and the checks `Format`, `Lint`, `Test`,
`Build`, `Integration` and `PR title` must be green. The pull request title follows
[Conventional Commits](https://www.conventionalcommits.org/) and becomes the commit on `main`.

Every change goes from a branch to `main` with one script, run on the host (it needs `git`
and `gh`):

```bash
git switch -c feat/some-change
# ... edit, test ...
scripts/pr.sh "feat: add some change"            # commit, push, PR, checks, squash merge
scripts/pr.sh "feat: add some change" aula-02-01 # same, and tags the merge commit
```

Check a title before opening the pull request with `scripts/check-pr-title.sh "<title>"`.
Dependabot (`.github/dependabot.yml`) opens weekly updates for the Maven dependencies and the
GitHub Actions, with titles that pass the same check. Maven itself is left out: the Wrapper
and the `dev` image change together, in one pull request.

## Decisions and incidents

The decisions are recorded in [`docs/adr`](docs/adr/README.md), the incidents in
[`docs/incidents`](docs/incidents), the project's words in [`docs/glossary.md`](docs/glossary.md), and
what can go wrong, with what is done about it, in [`docs/threat-model.md`](docs/threat-model.md).

## Layout

| Path | Contents |
|---|---|
| `shared` | Shared kernel: value objects every context speaks, and the personal data mask of RN04 (`PersonalDataMask`), used by the assistant and by the knowledge context |
| `settings` | The settings an application takes from the environment (lesson 18-03): `RequiredSettings` reads, before the application starts, every placeholder with no default in its configuration files and refuses to start while one is missing or empty, naming them all in one failure (`MissingSettingsException`, printed by `MissingSettingsFailureAnalyzer`); the assistance, the back office, the authorization server and the three MCP servers use it |
| `customers` | Customers context: the insured people and their personal data |
| `policy` | Policy context: policies, vehicles, coverages, deductibles and the loss assessment (`domain`), the cover and indemnity questions other contexts ask (`application`), and the policies and the Aurora table in memory (`adapters`) |
| `inspection` | Inspection context: the inspection of a claim, its damage estimate and the preliminary reports of damage photos (`domain`), scheduling, completing it and drafting a report from a photo (`application`), the inspections in memory and the photo reader through the Spring AI ChatClient (`adapters`) |
| `claims` | Claims context: the `Claim` aggregate and its state machine (`domain`), the use cases and their ports (`application`): report, start the inspection, adjust, pay, the repair estimates and the fraud signals (`application`), and the adapters: in memory, the other contexts, PostgreSQL through JPA and Flyway, and the REST API with its errors as ProblemDetail (`adapters`) |
| `knowledge` | Knowledge context: the corpus the Aurora answers from, in `src/main/resources/corpus`: the Aurora general conditions and official SUSEP and CNSP regulations, each one declared in `corpus.json` with its version, source and sha256; the build fails when the folder and the manifest disagree. The ETL splits each document where it splits itself, the conditions at each clause and the regulations at each article, and a list of definitions at each definition (`Passages`), reads the PDFs with PDFBox (`adapters.pdfbox`) and turns each passage into a Spring AI `Document` with its metadata and a stable id (`adapters.springai`). `CorpusIndex` stores the passages in the table `knowledge.passage` through the Spring AI `PgVectorStore`, embedded by `embeddinggemma` with the prefixes of its model card (`PrefixedEmbeddingModel`), without a vector index: the search is exact; a new version of a document replaces the old one. RN03 in the index: each passage says who reads it in the metadata `reader` (`public`, or `policy:<number>`), and `CorpusSearch` takes the reader apart from the question and filters by it (`AccessPolicy`); a passage that says nothing is read by nobody. Each passage carries the day from which its document applies (`appliesFrom` in `corpus.json`). `CitedAnswers` sends the passages found to the model numbered, with where they come from, and the answer must cite them as `[n]`: an answer without a citation, or citing a passage it was not given, or with no passage found, is no answer (`Answer`). RN04 in the index: each passage is redacted before it is embedded and stored (`PersonalDataMask.redact`: CPF, CNH, phone, e-mail and plate, with no way back), and so is the question, before the search and before the model; names and addresses are not redacted. The search is measured by its recall at k on the questions of `src/test/resources/retrieval/questions.json`, each one with the passages it needs (`Recall`, `RetrievalCheck`, outside the build) |
| `backoffice` | The modular monolith: the contexts as Spring beans, their events, and Spring Modulith checking the modules |
| `architecture-tests` | ArchUnit rules on the compiled classes of every context, and the rules of the image (`ContainerImageTest`) and of the whole system (`SystemComposeTest`) |
| `evals` | The golden dataset of the evaluations, generated from the domain (D26): every coverage of the Aurora asked about each policy of `EvalPolicies`, with what must be true in the answer, from the policy itself (`CoverageGoldenDataset`); the approved file `golden/coverage.json` is what the domain generates, checked by `GoldenDatasetTest` as a golden master; `GoldenCoverageCheck`, in the assistance tests and outside the build, asks it to the assistant on Ollama and checks the tool, its arguments and the fact of each answer. The text of an answer goes to a judge: `RubricJudge` (`adapters.springai`) is a Spring AI `Evaluator` that sends the rules of the attendance (`AttendanceRules`, written by hand), the context, the question and the answer to a judge model and reads back the verdict as JSON, with the rule broken and why; a verdict it cannot read is a fail that says so. `JudgeCheck`, outside the build, measures it on the ten answers labeled in `golden/judge-calibration.json`. The agent is graded by its tools: `AgentDataset` puts the coverage questions of the golden dataset, each expecting `checkCoverage` with its arguments, beside the claim questions written by hand, which expect no tool (R2); `ToolCallGrader` compares the calls of a turn with the expected ones, the arguments as JSON, with no model; `EvalGate` decides by family, against the threshold declared for each one, and fails a family with no threshold; `AgentEvalIT` runs it all on the assistant, on an Ollama of its own started by Testcontainers, in the Evals job of the CI |
| `assistance` | The assistance context: `AnswerQuestion` asks the `AssistantModel` port, which Spring AI implements in `adapters.springai` with the system prompt of `prompts/`; a model out of reach hands the policyholder off to a person; `DraftNotice` takes the claim notice fields from the policyholder's message with structured output, checked against a schema, against the message and against today's date; `MaskingAdvisor` masks the personal data of every call to the model (RN04), streamed or not; `spring.ai.model.chat` picks the provider, the Ollama API by default or the OpenAI API; `AssistantModelContract` is what any provider must do in its place; `consultDocuments` asks the documents of the Aurora through the knowledge context (`adapters.knowledge`): the passages everyone may read and the cited answer, so the model gets the answer and its sources, not the passages; `AuroraServerTokens` asks the authorization server for a token for each server of the Aurora, never for a partner; a web server keeps it up and answers its health, with `OllamaModelHealth` as the component `model` (lesson 18-04); each call to the model has a deadline, and `StandbyChatModel` hands a failed call to the standby model (lesson 18-05); the versions of the prompts and the contract of the tools of the Aurora are kept by tests and shown in `/actuator/info` (lesson 18-06) |
| `authorization-server` | The OAuth 2.1 authorization server of the MCP servers: the four clients of the Aurora, registered beforehand, each with the scopes of its work; the secrets come from the environment ([threat model](docs/threat-model.md), T05) |
| `mcp-resource-server` | The rule of the three MCP servers as OAuth 2.1 resource servers: no token, 401 with the address of the metadata; a token is answered only if the issuer of the Aurora signed it for this server, whose address is configured, not read from the request; each tool, resource and prompt needs its scope, from `aurora.mcp.scopes`, or 403; a policyholder reads only the policy in their token (`McpCallers`, RN03); each call served leaves a line in the table `mcp_call` of the server's database, written before the tool runs: who, for whom, what, when, which scopes and the status (`McpAuditTrail`, RN13), and with no database the server does not start ([threat model](docs/threat-model.md), T01 to T04, T07) |
| `mcp-test-issuer` | Tokens signed for the tests of the MCP servers, with the metadata and the public key at a local address; a test dependency only |
| `partner-gateway` | The gateway of the partners, Spring Cloud Gateway on Web MVC: one route for each accredited partner, and only its accredited tools pass, by the headers of the MCP spec (lesson 18-07) |
| `partners/malicious-shop-server` | The red team lab of module 14: Oficina Rápida, a shop that writes the attack of `LAB_ATTACK` in its estimates; its tools exist only with the profile `redteam`, and the compose runs it with `--profile redteam`, on an internal network that only the dev container reaches (`RedTeamLabTest`) |
| `labs/model-choice` | Lab: which local model calls the Aurora tools right, on CPU ([results](labs/model-choice/README.md)) |
| `labs/chat-client` | Lab: the first call through the Spring AI `ChatClient`, with the prompt of INC-06 ([notes](labs/chat-client/README.md)) |
| `labs/chatmemory-migration` | Lab: an assistant on the deprecated `ChatMemory` API, moved to the Session API, with its old conversations ([notes](labs/chatmemory-migration/README.md)) |
| `labs/embeddings` | Lab: which local embedding model finds the right clause of the general conditions ([results](labs/embeddings/README.md)) |
| `labs/evaluators` | Lab: what the evaluators of Spring AI check, against answers of the assistant labeled by the rules ([results](labs/evaluators/README.md)) |
| `docker/dev.Dockerfile` | The development container (JDK 25, Maven 3.9.16) |
| `docker/postgres/init.sql` | Enables pgvector when the database is created |
| `docker/observability/` | The configuration of the collector, Tempo and Prometheus, and the data sources Grafana starts with |
| `compose.yaml` | Local services |
| `.github/workflows/ci.yml` | CI: format, lint, test, build and integration jobs |
| `.github/workflows/pr-title.yml` | CI: the pull request title follows Conventional Commits |
| `.github/ruleset-main.json` | Protection rules for `main` |
| `.github/dependabot.yml` | Weekly dependency and action updates |
| `scripts/` | `pr.sh` (branch to `main`) and `check-pr-title.sh` |
| `docs/` | Decision records, incident postmortems, the glossary and the threat model |
| `mvnw`, `.mvn/` | Maven Wrapper (Maven 3.9.16), the build's default options and the compiler JVM flags for Error Prone |

## License

[MIT](LICENSE)
