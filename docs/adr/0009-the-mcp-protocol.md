# ADR 0009: The MCP protocol

- **Status:** Accepted
- **Date:** 2026-12-02
- **Module:** 10, MCP: fundamentals and the 2026-07-28 spec
- **Amended:** 2026-12-03, one consequence corrected by a measurement of lesson 11-01 (ADR 0010)

## Context

At the end of module 09 every tool of the assistant runs in its own process: `checkCoverage`
calls a port, which calls the policy context, in the same deploy. Policy and knowledge are Maven
dependencies; claims come over the HTTP API of the back office. The three pairs cost 347 lines on
the assistant side, and a second AI application would pay them again. Modules 11 and 12 move the
tools of policy, claims and inspection, and the tools of the partners, to MCP servers, and make
the assistant an MCP client. In INC-10, the first integration of that kind, the server moved to
the 2026-07-28 spec and the assistant, configured with the Spring AI defaults, stopped starting.
Module 10 has no code in the Aurora: it decides how the Aurora speaks MCP, measured on a
prototype server and client (Spring AI 2.1.0, MCP Java SDK 2.2.0) and on the reference server of
the MCP project.

## Decision

1. **Policy, claims, inspection and the partners become MCP servers; the knowledge context stays
   in the process of the assistant.** A tool over the network is a request that can be slow, fail
   or be refused, so not every context becomes a server. The partners (repair shop and tow truck)
   publish tools the Aurora does not write, which is where one protocol pays most.
2. **Each MCP server is an open-host service, and its catalog is a published language, written by
   the team of the server.** Names, descriptions and schemas are the language of the tool, not the
   domain exposed: the lessons of module 08 (the list of coverages with `OTHER`, refusals as
   answers, descriptions measured) move to the server side, and an MCP tool is an inbound adapter
   of its context (module 11).
3. **The client is conformist with the servers of the Aurora and translates the partners.** The
   Spring AI client hands the model the description and the schema of the server, word for word;
   with a partner, which is not trusted (RN15), an anticorruption layer filters and translates
   (lesson 12-03).
4. **Tools are for the model; resources and prompts are asked by the code of the assistant.** The
   Spring AI client hands the model only the tools. A resource is attached when the application
   knows it helps (the policy of the policyholder who is talking, only after module 13 says who
   that is); a prompt is chosen by the user.
5. **The modern protocol, 2026-07-28, on both sides, written in the configuration.**
   `spring.ai.mcp.server.protocol=MODERN` on every server and `protocol: MODERN` on every client
   connection, never the default: the default of a Spring AI 2.1 connection is the legacy
   protocol. Spring AI offers no dual-era side, so both sides move together.
6. **No session: any instance answers any request.** State that spans requests travels in the
   request. `spring.ai.mcp.server.modern.request-state-secret` has the same value on every
   instance of a server; with no value, each process seals the `requestState` with its own key.
7. **The catalog is a contract.** It has no version number: the SHA-256 of the canonical JSON of
   `tools/list` changes with one word of a description. The catalog of each Aurora server is a
   snapshot checked in the build (lesson 11-09); the catalog of a partner is pinned by hash when
   it is accredited, and a change blocks the tool until a new approval (RN15).
8. **The Aurora names the tools and decides what to trust.** The prefix of a tool name is the name
   of the client connection, chosen in the configuration, never the `serverInfo` of the server.
   Annotations (`readOnlyHint`, `destructiveHint`) are hints: the confirmation of a tool is
   decided by its name on the assistant side (module 08), not by what the server declares.
9. **The MCP Inspector is pinned to 2.16.0 and run with `--protocol-era modern`** to look at a
   server; it speaks the legacy protocol by default.

## Measurements

Taken in the module 10 lessons, with the prototype in `dev-env/reference-app/p3-mcp-modern`
(Spring AI 2.1.0, MCP Java SDK 2.2.0, Java 25) in its own compose with no published ports, the
MCP Inspector 2.16.0 and, in lesson 10-07, the reference server
`@modelcontextprotocol/server-everything` 2.4.0. The chat model is `qwen3:8b` on the Ollama of
that compose.

| What | Result | Lesson, date |
|---|---|---|
| Legacy client (the default), modern server | The application does not start: `mcpSyncClients`, "Client failed to initialize", a 400 with `-32020` "Missing required header: Mcp-Method" | 10-01, 2026-12-02 |
| `initialize` with the headers of the new spec | `-32022`: 2025-11-25 not supported, "supported protocol versions: 2026-07-28" | 10-01, 2026-12-02 |
| Modern client, legacy server | Starts; fails at the first tool listing: `-32601` "Session ID missing" | 10-01, 2026-12-02 |
| Modern client, modern server | Two tools; "a franquia é de R$ 2.500,00" in 15,157 ms | 10-01, 2026-12-02 |
| The three pairs of the assistant at `aula-09-12` | Tool, translation, port and use case: policy 79, 50 and 32; claims 40, 42 and 39; knowledge 31, 27 and 7; 347 lines | 10-02, 2026-12-02 |
| What the Spring AI client hands the model | The description and the schema of the server word for word; only the name changes (`aurora_policy_checkCoverage`) | 10-03, 2026-12-02 |
| A server with tools, a resource template and a prompt | The client hands the model the two tools and asks only `tools/list`; `checkCoverage` with no `coverage` comes back as a result with `isError: true` | 10-04, 2026-12-02 |
| A request built by hand, one requirement at a time | No `Mcp-Method` or no `MCP-Protocol-Version`: `-32020`; `_meta` with no client capabilities: `-32602`; a header that differs from the body: `-32020`; `tools/delete`: 404 with `-32601`; GET: 405 | 10-05, 2026-12-02 |
| A made-up `Mcp-Session-Id`, and two instances in turn | Ignored, 200; four calls alternated between two instances, four answers | 10-05, 2026-12-02 |
| No `request-state-secret` | "generated a random per-process key. State sealed by this instance cannot be opened by another instance" | 10-05, 2026-12-02 |
| `server/discover` asking for 2027-01-01 | `-32022` with `supported: ["2026-07-28"]` | 10-06, 2026-12-02 |
| Two servers with the same `serverInfo` name | Prefixes from the connection names: `aurora_policy_` and `parceiro_` | 10-06, 2026-12-02 |
| SHA-256 of the catalog | The same after a resource and a prompt were added; another one after "Consulta" became "Verifica" in a description | 10-06, 2026-12-02 |
| The same `echo` call in the two eras, through the Inspector | Legacy: 9 HTTP requests, a session, an open GET, a POST answering the server's `roots` request, 21 tools. Modern: 8 requests, no session, `Mcp-Method` and `Mcp-Name`, 23 tools | 10-07, 2026-12-02 |
| The server restarted | Legacy: 404, `-32001` "Session not found", with the Inspector still showing "Connected"; modern: the same answer | 10-07, 2026-12-02 |

## Alternatives rejected

- **Keeping the legacy protocol.** The servers of the Aurora are new, and the spec they would
  follow has been replaced; a session ties a client to one instance and dies with it when the
  server restarts (lesson 10-07).
- **Moving only one side.** The failure only moves: from the start of the assistant to the first
  question of a policyholder (lesson 10-01).
- **The Spring AI default for the connection.** It is the legacy protocol; nobody wrote it, and
  that is INC-10.
- **Publishing the domain as the catalog.** Each refactoring of the domain would break every
  client, and the lessons of module 08 would be lost (lesson 10-03).
- **Every context as an MCP server.** Each one would pay the network: a method call becomes a
  request that can be slow, fail or be refused (lesson 10-02).
- **Attaching resources on every request.** They cost tokens even when nobody uses them; the
  application attaches what it knows helps (lesson 10-04).
- **The `serverInfo` name as the prefix, and the annotations as the rule.** The spec says neither
  is to be relied upon (lessons 10-04 and 10-06).

## Consequences

- The modern server of Spring AI answers the `initialize` of a legacy client with `-32020`, a
  header error, without the supported versions the spec asks for; a partner on the legacy
  protocol will read a header error, not a version error.
- The modern client does not contact the server when the application starts, so a server that is
  down or on another protocol shows up at the first question of a policyholder, not at the
  deploy.
- The Spring AI client opens no `subscriptions/listen`. The modern client keeps `tools/list` for
  the `ttlMs` the server allows and, with 0, lists before each use (measured in lesson 11-01; the
  single listing of lesson 10-04 was one question). It sees a changed catalog at the next use and
  hands it to the model word for word, so seeing the change does not protect the policyholder: the
  snapshot in the build is what catches it (INC-11, module 11). *Amended on 2026-12-03: this
  consequence first said that the client lists the tools once.*
- `@McpTool` declares `destructiveHint: true` by default, and the prototype tools, which only
  read, are published as destructive; module 11 declares the hints (lesson 11-03).
- The Spring AI 2.1 reference describes a prefix only for repeated names (`alt_1_`); the version
  measured prefixes every tool with the connection name. A change of version is measured again.
- The caching hints of the prototype are zero and private (`discover-ttl`, `list-ttl`): every
  listing goes to the server.
- Who calls a server is anyone on the network until module 13 adds OAuth 2.1 and scopes per tool.
