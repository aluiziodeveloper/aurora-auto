# Architecture decision records

One file per decision, numbered in order. A decision is never edited away: when it changes, a
new record supersedes it and the old one says so in its status.

| ADR | Decision | Status |
|---|---|---|
| [0001](0001-toolchain-and-workflow.md) | Toolchain, development environment and workflow | Accepted |
| [0002](0002-domain-model.md) | The domain model: bounded context modules, value objects, money, the policy aggregate | Accepted |
| [0003](0003-taming-the-legacy-claims.md) | Taming the legacy claims service: characterization, golden master, calisthenics, the claim aggregate, the total loss rule | Accepted |
| [0004](0004-application-layer-and-adapters.md) | The application layer and adapters: use cases and ports, idempotency, contract tests, the modular monolith, the REST edge | Accepted |
| [0005](0005-spring-ai-behind-ports.md) | Spring AI behind ports: the model ports, hand-off on failure, versioned prompts, checked structured output, the photo report, RN04 as an advisor, streaming, the provider by configuration, the port contract | Accepted |
| [0006](0006-sessions.md) | The conversation as a session: behind the port, masked from every source, the view cut by turns, the summary trusted for nothing, the log in PostgreSQL, the search tool, no ChatMemory | Accepted |
| [0007](0007-tool-design.md) | Tool design: a tool per use case, descriptions in Portuguese, errors as answers, limits per turn and budget per conversation, the whole catalog, the approval limit as a confirmation policy, every call audited | Accepted |
| [0008](0008-retrieval.md) | Retrieval: `embeddinggemma` with prefixes, a corpus everyone may read in a manifest, split where the document splits, an exact search in PostgreSQL, the reader in each passage (RN03), no source no answer, nothing personal stored (RN04), recall at k, the documents as a tool | Accepted |
| [0009](0009-the-mcp-protocol.md) | The MCP protocol: policy, claims, inspection and the partners as servers, each catalog a published language written by its team, conformist with the Aurora and translating the partners, tools for the model, the modern protocol on both sides in the configuration, no session, the catalog as a contract, the names and the trust decided by the Aurora | Accepted |
| [0010](0010-the-mcp-servers.md) | The MCP servers: an application per context with the tools in its inbound adapter, translated by symbol, only the beans the tools use, only what the context decides alone, the refusals as protocol errors, the secret checked at start, tests with the real client, the catalog as a snapshot in the build, the partners as other companies | Accepted |
| [0011](0011-the-assistance-agent.md) | The assistance agent: a conformist MCP client of the Aurora servers, no partner tool for the model, one mask per question, a list of tools per agent, the open conversation for the agent and the rules and the money for the code, the notice agent with its receipts, the inspection of the claim of the conversation, scripted tests of a model that errs | Accepted |
| [0012](0012-identity-and-authorization.md) | Identity and authorization: the threats as a document checked in the build, one authorization server with the clients registered beforehand, the MCP servers as resource servers by their configured address, the scope before the tool with the 403 of the spec, the owner from the token, the tool that writes only in its environment, a token per server for the assistant | Accepted |
| [0013](0013-red-team-defenses.md) | Red team defenses: an isolated lab, what a partner writes is data (RN15), the tool of a partner pinned by its hash, an input guardrail of the domain, the assistance on behalf of the policyholder, the hidden context held in the answer, every attack a regression test and a check with the model | Accepted |
