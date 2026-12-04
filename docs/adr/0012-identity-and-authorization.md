# ADR 0012: Identity and authorization

- **Status:** Accepted
- **Date:** 2026-12-04
- **Module:** 13, security I: authorization

## Context

ADR 0010 built the MCP servers of the Aurora and ADR 0011 made the assistant their client. None
of them knew who was calling. Module 13 opened with INC-13: the Aurora gave the Oficina Centro
the address of the inspection server so it could follow the cars it repairs, and the audit found
reads of claims of other shops and estimates authorized on the claims server. Reproduced on the
Aurora in lesson 13-01, a client that wrote `oficina-centro` in its `clientInfo`, with no
credential, read the inspection of any claim, five policies by trying a hundred sequential
numbers, and authorized two estimates, its own and another shop's.

The module separates three questions: who calls (identity), what it may do (scope and
environment) and over what (ownership, RN03). The MCP authorization spec of 2026-07-28 answers
the first with OAuth 2.1: the server is a resource server, the client asks an authorization
server for a token for that server, and the server checks that the token was issued for it.
Proof P4 (2026-11-26) ran the libraries of the Spring AI community on a prototype and measured
what they do by default.

## Decision

1. **The threats are a document of the repository, checked in the build.** `docs/threat-model.md`
   has one row per threat, with its STRIDE or `LLMnn:2026` categories, its evidence, a decision
   (`fix`, `accept` or `remove`), an owner and the test that reproduces it, `pending` until the
   fix exists. `ThreatModelTest` fails when a threat has no decision or owner, or names a class
   that does not exist (D88).
2. **One authorization server, with the four clients of the Aurora registered beforehand and one
   scope per resource and action.** The `authorization-server` module (Spring Authorization
   Server, `mcp-authorization-server-spring-boot` 0.1.15) registers `aurora-assistance`,
   `oficina-centro` and `aurora-adjuster` by `client_credentials`, and `aurora-app`, public, by
   authorization code with PKCE. The scopes: `policy.coverage.read`, `policy.summary.read`,
   `inspection.status.read`, `claim.repair.authorize`. Dynamic client registration is off: it
   is on by default in 0.1.15, and deprecated in the spec. Tokens last five minutes; secrets,
   issuer and user come from the environment, with no default (D90).
3. **The three MCP servers are resource servers through one module, and the audience is checked
   against the address the server is configured with, never the one of the request.**
   `McpResourceServer` keeps the 401 with `resource_metadata` and the metadata of RFC 9728 from
   `mcp-server-security`, and checks the token with Spring Security: signature by the keys of
   the issuer, issuer, expiry, and `aud` containing `AURORA_MCP_RESOURCE`. The keys are fetched
   lazily, so a server starts with the authorization server down (D91).
4. **The scope is checked over HTTP, before the tool runs, and a missing scope is the 403 of the
   spec.** `McpScopes` reads `Mcp-Method` and `Mcp-Name` (the SDK refuses a header that differs
   from the body) and requires the scope of the name, from `aurora.mcp.scopes`; a name not in
   the map is refused, and a server without the map does not start. The refusal is
   `WWW-Authenticate: Bearer error="insufficient_scope", scope="..."`, which reaches the code of
   the client, not a text the model reads (D92).
5. **The owner comes from the token, never from the arguments, and what is not yours is answered
   as what does not exist (RN03).** The token of a person carries `policy_number`, written by the
   authorization server; `McpCallers` lets that person read only that policy and its
   inspections, the clients in `aurora.mcp.aurora-clients` (the assistance and the adjuster) read
   all, and any other client reads nothing that has an owner. The tools and the resource receive
   the rule as a predicate, so the contexts do not depend on Spring Security; the inspection
   keeps the policy number of its claim (D93).
6. **A tool that writes exists only with the right scope and in the right environment (RN12).**
   `authorizeRepair` is published only by a claims server started with the profile `writes`.
   With no profile the catalog is empty and a call is `Unknown tool`, whatever the token: the
   model never reads a tool it cannot use (D94).
7. **The assistant is an OAuth 2.1 client with one token per server of the Aurora, and no token
   for a partner.** `AuroraServerTokens` asks, by `client_credentials`, for a token for each
   connection in `aurora.assistance.auth.scopes`, with the scopes of its work there and the
   address of the connection as the `resource` (RFC 8707). Without a token, the server is out of
   reach, as if it were down, and the assistant hands off to a person (D95).

## Measurements

Taken in the module 13 lessons, in the `dev` container of the compose of the Aurora (Spring
Security 7.2, Spring Authorization Server, `mcp-server-security` and
`mcp-authorization-server-spring-boot` 0.1.15, MCP Java SDK 2.2.0, Java 25), with the jars of
the servers and of the authorization server, and tokens of the authorization server.

| What | Result | Lesson, date |
|---|---|---|
| INC-13: a client named `oficina-centro`, no credential | The inspection of its claim and of another shop's claim, `SCHEDULED`; 5 of 100 policy numbers read, the other 95 `Resource not found`; both estimates, R$ 3.200,00 and R$ 4.100,00, `AUTHORIZED`; three equal runs | 13-01, 2026-12-04 |
| Dynamic client registration with no configuration, 0.1.15 | A client named "intruso" registered (201); with it off, no `registration_endpoint` | 13-05, 2026-12-04 |
| The audience check of the library (P4), by the URL of the request | A token of the inspection server, sent to the policy server with `Host: inspection-server:8080`, answered (200); with the configured address, 401 "The aud claim is not valid" | 13-06, 2026-12-04 |
| The servers with no scope check | No scope, 200; the shop listed the catalog of the policies, 200; after: 403 `scope="policy.coverage.read policy.summary.read"` | 13-07, 2026-12-04 |
| CSRF on, with the new access-denied handler | A request with no token, 403 instead of 401 | 13-07, 2026-12-04 |
| Ownership, before the rule | Policy 000124 read whole by Maria; the shop read a policy; Maria's inspection to João and to the shop | 13-08, 2026-12-04 |
| Maria's login with PKCE, by `curl`, on the jar | The token: `sub` `maria`, `aud` of the policy server, `policy_number` `AUR-2026-000123` | 13-08, 2026-12-04 |
| The claims server with no profile | `"tools":[]`, `Unknown tool: authorizeRepair`; with `writes`, the tool | 13-09, 2026-12-04 |
| The assistant with no client, the authorization server out of reach | 13 tests of the assistant failed with `ClientAuthorization [invalid_token_response]` instead of handing off | 13-10, 2026-12-04 |
| The assistant against the real protected policy server | `[checkCoverage, listCoverages]`; with a wrong secret, `invalid_client` and no request to the server | 13-10, 2026-12-04 |
| INC-13 again, each server as its application declares it, protected, with the shop's credentials at the real authorization server | No token: 401 on the three; asking for `policy.summary.read` or `claim.repair.authorize`: `invalid_scope`; the 100 policy numbers: 100 × 401 with no token or with its inspection token, 100 × 403 with its token for the policy server; `authorizeRepair`: 403 `scope="claim.repair.authorize"`, both estimates still open; the inspections, with its token: "ainda não tem vistoria" for both claims | 13-11, 2026-12-04 |

## Alternatives rejected

- **The audience check of `mcp-server-security`, `validateAudienceClaim(true)`.** It builds the
  expected resource from the URL of the request, whose host the client writes (lesson 13-06).
- **The denial inside the result of the tool, as in P4.** "Access Denied" reached the model as
  text and became "a apólice não cobre para-brisa" (T16; lesson 13-07).
- **Filtering the catalog tool by tool for each caller.** The descriptions are already public in
  the snapshot of the repository; the refusal of the call is what protects (lesson 13-07).
- **The policy number from the arguments of the tool.** The model or the caller writes them
  (lesson 13-08).
- **Telling "not yours" from "does not exist".** The difference tells which numbers exist, the
  enumeration of INC-13 (lesson 13-08).
- **A property to turn the writes off.** The profile turns them on, so forgetting it leaves the
  server unable to write, the cheap mistake (lesson 13-09).
- **One token for the three servers.** It would have three audiences, and a server would accept
  a token that also opens the others (lesson 13-10).
- **The starter of the OAuth 2.0 client in the assistant.** It serves nothing over HTTP and has
  no filter chain to configure (lesson 13-10).

## Consequences

- The shop reads nothing that has an owner, not even the inspection of the cars it repairs, until
  the Aurora knows which claims are its work (module 15). INC-13 is closed by refusing more than
  the incident needed.
- One person logs in to the app, from the environment, until there is a directory of the
  policyholders; the app has no refresh token, and one would not carry `policy_number`.
- The back office REST API, which the assistance calls to authorize a repair, still has no
  authentication (T06): it runs only in the `dev` container, with no published port, until
  module 18 deploys it.
- No server records who called a tool (T07); the audit trail of module 16 does.
- The `resource_metadata` of the 401 is built from the request, as the library does; module 18
  reviews it, with HTTPS and a proxy.
- The test servers of the assistant do not check tokens: `ServerTokensTest` checks what the
  assistant sends, and the server tests check what the servers accept.
- What the model says about a refusal is not checked yet (T16, module 17), and the attacks that
  go through the model, injection and tool poisoning, are module 14.
