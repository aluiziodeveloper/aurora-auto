# ADR 0010: The MCP servers

- **Status:** Accepted
- **Date:** 2026-12-03
- **Module:** 11, MCP servers

## Context

ADR 0009 decided how the Aurora speaks MCP: policy, claims, inspection and the partners become
servers, each catalog a published language, on the modern protocol written in the configuration.
Module 11 builds those servers. It opened with INC-11: the policy team renamed a parameter and
rewrote its description in the words of the domain, and the assistant began to deny windshield
coverage, with every request answered 200. Each server of the Aurora is now an application of
its own; the two partners, the repair shop and the tow company, are simulated as applications of
other companies in the same repository. The assistant does not call any of them yet: module 12
makes it the MCP client.

## Decision

1. **Each MCP server is a Spring Boot application of its own, in a `<context>-server` Maven
   module; the tools live in the context, in the inbound adapter `adapters.mcp`.** The context
   depends only on `spring-ai-mcp-annotations`, optional; the starter
   `spring-ai-starter-mcp-server-webmvc` is in the server module. `PolicyTools` is not a
   `@Component`, so the back office does not load it (D66).
2. **`@McpTool` is an inbound adapter: it translates between the catalog and the domain by
   symbol, declares the hints, and talks only to the application and the domain of its own
   context.** `AskedCoverage.of(CoverageType)` maps each value of the domain, with one test per
   value; a rename in the domain does not change the catalog. `McpAdapterTest` (ArchUnit) keeps
   the MCP annotations in `adapters.mcp` and the adapter's dependencies to Java, JSpecify, the MCP
   annotations and its own context (D67).
3. **A server declares only the beans its tools use, and does not carry a database they do not
   use.** The claims server declares an in-memory estimate repository, the use case and the tools,
   and its dependency on `claims` excludes JPA, Flyway and PostgreSQL (D68).
4. **A server publishes only what its context decides alone; a step that changes another context
   is published by the owner of the step.** The inspection server publishes `inspectionStatus`, a
   reading with no estimate (RN16); scheduling an inspection changes the claim first (RN07), so it
   is a tool of the claims server (D69).
5. **The adapter translates a refusal of the context to the error of the protocol, and a prompt
   writes the role of its message.** A resource that does not exist is `-32602` "Resource not
   found" with the URI in `data`, through `McpException.invalidParams`; a prompt returns a
   `GetPromptResult` with a `USER` message, never a `String` (D70).
6. **A server secret comes from the environment and is checked by the application at start; the
   servers test that they speak only the 2026-07-28 spec.**
   `request-state-secret: ${AURORA_MCP_REQUEST_STATE_SECRET}` with no default, and an
   `InitializingBean` that asks the `Environment` for the key and refuses an empty one. Each
   server tests `server/discover` and the `-32022` of a legacy version (D71).
7. **The MCP integration tests use the Spring AI client as the assistant will, in a second
   context in the same JVM.** The server starts with `@SpringBootTest(RANDOM_PORT)`; the client is
   a non-web `SpringApplicationBuilder` over a class with only `@EnableAutoConfiguration`, with
   the server side off and `protocol=MODERN` written on the connection. Requests built by hand are
   kept for what only the protocol shows (D72).
8. **The catalog of each Aurora server is a snapshot in the repository, compared word for word in
   the build; accepting a change is copying the published catalog over the snapshot in the same
   pull request.** `tools/list` sorted by name, keys sorted, one per line, in
   `src/test/resources/catalog/tools.json`; the failure message gives the `diff -u` and the `cp`
   (D73). This is decision 7 of ADR 0009 for the servers of the Aurora.
9. **The partners are applications of other companies: modules in `partners/` with their own
   packages, no dependency on any module of the Aurora, each on a compose network of its own that
   only the `dev` container reaches.** Their catalogs are written as the partner would write them:
   no hints, no request-state key. The tow company keeps RN10 on its side: the same `requestId`
   returns the same dispatch. The build of the Aurora does not check their catalogs; their hash is
   pinned at accreditation (RN15, lesson 14-08) (D74).

## Measurements

Taken in the module 11 lessons. Lessons 11-02 to 11-09 and 11-11 ran in the `dev` container of
the compose of the Aurora (Spring AI 2.1.0, MCP Java SDK 2.2.0, Java 25); 11-01, 11-10 and the
end of the module ran on the prototype of module 10 (`dev-env/reference-app/p3-mcp-modern`) in its
own compose with no published ports, with `qwen3:8b` at temperature 0 and seed 42.

| What | Result | Lesson, date |
|---|---|---|
| INC-11: the description of `coverage` changed to "O CoverageType da cobertura consultada", with the assistant running | The model sent `coverageType=troca de para-brisa` instead of `GLASS`; "não cobre a troca de para-brisa"; every MCP request 200; a new assistant answered the same | 11-01, 2026-12-02 |
| Only the parameter renamed, the description kept | `GLASS`, the right answer; three catalogs, three hashes (`9a07c1ae…`, `422bdcdd…`, `c7880b17…`) | 11-01, 2026-12-02 |
| The policy server without `protocol: MODERN` | Starts with both tools registered; `/mcp` answers 404 and `/sse` opens an event stream | 11-02, 2026-12-03 |
| `GLASS` renamed `WINDSHIELD` in the domain | The catalog hash stays `0ed72f2a…`; `listCoverages` broke while the way back was `valueOf`, and passed with the mapping by symbol | 11-03, 2026-12-03 |
| The claims server with the whole `claims` dependency | "Failed to configure a DataSource"; with the exclusions, the jar has no database library | 11-04, 2026-12-03 |
| The inspection server reading the `adapters.spring` of its context | Does not start: the photo reader asks for a `ChatClient.Builder` | 11-05, 2026-12-03 |
| A resource that does not exist | The exception of the context: `-32603` and a WARN with a stack trace; `McpException.invalidParams`: `-32602` "Resource not found" with HTTP 400 | 11-06, 2026-12-03 |
| A prompt that returns `String` | An `assistant` message | 11-06, 2026-12-03 |
| `${AURORA_MCP_REQUEST_STATE_SECRET}` with no variable | The text of the placeholder, 34 bytes, bound as the key, with no warning; a 5-byte key: "must be at least 32 bytes; it is 5" | 11-07, 2026-12-03 |
| A `tools/list` on 2025-11-25; two instances with the same key | `-32022`; four alternated calls answered, no warning | 11-07, 2026-12-03 |
| The client of the tests with no `protocol` on the connection | The client context does not start: `-32020` "Missing required header: Mcp-Method" (INC-10 in the build) | 11-08, 2026-12-03 |
| A remote tool through the `ToolCallback` | The model receives the content list `[{"text":"{...}"}]`, not the JSON of module 08 | 11-08, 2026-12-03 |
| The change of INC-11 on the policy server | 1 of 152 tests of `shared`, `policy` and `policy-server` fails: the snapshot, not the test with the real client | 11-09, 2026-12-03 |
| A tool with no `annotations` | `destructiveHint: true`, `idempotentHint: false`, `openWorldHint: true`, `readOnlyHint: false` in the diff | 11-09, 2026-12-03 |
| A partner tow tool whose description asks to charge a fee by PIX | The model added the charge to the answer, with the same arguments and result; the hash changed (`27992e3b…` to `1b904fb9…`) | 11-10, 2026-12-03 |
| The partners in the compose | The same `dispatchTow` twice: `GR-000001` both times, one dispatch in the log; the estimate of BRA2E19 totals 5,170.00; a plate not in the shop: `isError: true` with the message twice; the four tools publish `destructiveHint: true`; the tow server resolves only `dev` | 11-11, 2026-12-03 |
| The INC-11 reproduction again, and the change on the policy server again | The same arguments, answers and hashes as 11-01; again 1 of 152 tests fails | 11-12, 2026-12-03 |

## Alternatives rejected

- **The server inside the back office.** A Spring AI application publishes one MCP endpoint, and
  the policy team would lose its own deploy (lesson 11-02).
- **The tools in the server module.** The catalog is the published language of the context,
  written by its team (lesson 11-02).
- **Mapping the catalog to the domain by name (`valueOf`).** A rename in the domain breaks the
  catalog without changing its hash (lesson 11-03).
- **Excluding auto-configurations instead of dependencies.** It hides the dependency instead of
  removing it (lesson 11-04).
- **Scheduling the inspection on the inspection server.** It left the claim reported, and the
  estimate would be refused later (lesson 11-05).
- **Throwing the exception of the context from a resource.** The client cannot tell a policy that
  does not exist from a broken server (lesson 11-06).
- **Trusting a placeholder with no default.** The binder takes its text as the key (lesson 11-07).
- **Only the hash of the catalog, and a property that rewrites the snapshot.** The hash says that
  it changed, not what; the copy is the act of accepting (lesson 11-09).
- **Checking the catalog of the partners in the build of the Aurora.** In production their code is
  not the Aurora's (lesson 11-10).
- **One network for both partners.** The tow server reached the repair shop (lesson 11-11).

## Consequences

- INC-11 is caught in the build of the Aurora: a change of a description fails the snapshot, and
  only a person accepts it. In the Aurora the `coverage` parameter also has an `enum`, which is
  catalog too: a change to it fails the same test.
- The resource `aurora://policies/{policyNumber}` reads any policy without knowing who asks; RN03
  needs the identity of module 13. Amended in lesson 13-08: see the last consequence.
- The assistant does not ask for resources or prompts yet; module 12 decides when.
- The model receives a remote tool as a content list (`[{"text":...}]`); the tool results of the
  assistant change shape when module 12 connects it.
- Resources and prompts are outside the snapshot; only the tools are.
- The three servers repeat the bean of the key, the snapshot test and the method that builds a
  request.
- The partners publish `destructiveHint: true` on every tool and fail with `isError: true` and the
  message twice; the anticorruption layer of lesson 12-03 translates what they send.
- The `requestId` that makes a tow idempotent has to be born on the Aurora side, from the claim,
  so that a repeated notice does not send a second tow truck (RN10, module 12).
- The estimate of the repair shop for BRA2E19, 5,170.00, is above the approval limit of RN02;
  module 12 asks for a person.
- Nobody authenticates a caller of any server until module 13. Amended in lesson 13-06: the three
  servers import `McpResourceServer` and answer only a token that the authorization server of
  13-05 issued for them (threat model, T01). Amended in lesson 13-07: each tool, resource and
  prompt has a scope, in `aurora.mcp.scopes`, checked by the `Mcp-Name` header before it runs;
  without it, 403 with the scope it needs (T02). Amended in lesson 13-08: a policyholder reads only the policy in
  their token, and its inspections; the clients in `aurora.mcp.aurora-clients` read all; anyone
  else, nothing that has an owner; what is not yours is answered as what does not exist (T03, T04).
  Amended in lesson 13-09 (RN12): `authorizeRepair`, the only tool that writes, exists only on a
  claims server started with the profile `writes`; with no profile, the catalog has no tool and a
  call is `Unknown tool` (T02).
- ADR 0009 said the Spring AI client lists the tools once. Lesson 11-01 measured that the modern
  client follows the `ttlMs` of `tools/list` and, with 0, lists before each use; ADR 0009 was
  amended.
