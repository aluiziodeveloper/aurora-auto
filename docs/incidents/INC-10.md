# INC-10: The integration that stopped on the new spec

- **Date:** 2026-12-02
- **Module:** 10, MCP: fundamentals and the 2026-07-28 spec
- **Status:** Mitigated; the protocol is decided in ADR 0009 and written in the configuration of
  both sides by the policy server (module 11) and the MCP client of the assistant (module 12)
- **Reproduction:** lesson 10-01, `dev-env/capturas/10-01` on the prototype server and client
  (Spring AI 2.1.0, MCP Java SDK 2.2.0) in their own compose; again at the end of the module,
  `dev-env/capturas/10-08`

## Summary

The first MCP integration of the assistant was configured with the Spring AI defaults: nobody
wrote the protocol of the client connection, and a Spring AI 2.1 connection speaks the legacy
protocol, with the `initialize` handshake and a session. The policy team moved its server to the
2026-07-28 spec, the modern protocol, which has neither. The assistant did not change a line, and
at the next deploy it did not start: no policyholder could open the chat, not even to ask about a
windshield.

## Impact

Reproduced on 2026-12-02 with the prototype server (`checkCoverage` and `getClaimStatus`, fixed
data) and a client of the assistant:

- Legacy client, modern server: the application stops while creating its beans. The bean
  `mcpSyncClients` fails, "Client failed to initialize by explicit API call", caused by a 400 with
  `-32020` "Missing required header: Mcp-Method". The legacy client talks to the server before the
  application is ready, so the whole application falls, not only the policy tool.
- The same `initialize` with the headers of the new spec gets `-32022`: "Unsupported protocol
  version 2025-11-25: this server does not support the initialize handshake; supported protocol
  versions: 2026-07-28". The real client got the first answer, which speaks of a header.
- Moving only the client to modern, against a legacy server: the application starts and fails at
  the first listing of the tools, `-32601` "Session ID missing", in front of a policyholder.
- The MCP Inspector 2.16.0, with its defaults, got the same `-32020` from the modern server.

## Cause

- **Nobody wrote the protocol.** The connection took the default of the framework, and the
  default is the protocol the spec replaced.
- **The two protocols do not speak to each other, and no side of Spring AI speaks both.** A
  legacy client expects a handshake that no longer exists; a modern client does not send the
  session a legacy server requires.
- **The error named a header, not a version.** The modern server lists the supported versions
  only when the request already carries the new headers, not in the error a legacy client
  receives.
- **The two teams deploy apart.** That is what MCP buys, and it makes the protocol version a
  contract between them.

## Fix

- The Aurora speaks the modern protocol, 2026-07-28, on both sides, written in the configuration:
  `spring.ai.mcp.server.protocol=MODERN` on every server, `protocol: MODERN` on every client
  connection, never the default (ADR 0009, decision 5). Module 11 builds the servers with it, and
  the client of module 12 connects with it.
- The catalog of each server is a contract checked in the build (lesson 11-09), and the tool names
  and the trust in the annotations are decided by the assistant (ADR 0009, decisions 7 and 8).
- Anyone looking at a server uses the MCP Inspector 2.16.0 with `--protocol-era modern`.

The reproduction, run again at the end of the module (2026-12-03 02:21 UTC), gave the same
results: the legacy client still does not start against the modern server, and the modern client
still fails against a legacy server. With both sides modern, the client listed
`aurora_policy_checkCoverage` and `aurora_policy_getClaimStatus`, and `qwen3:8b` answered "A sua
apólice AUR-2026-000123 cobre a troca de para-brisa, e a franquia é de R$ 2.500,00." in 30,149 ms,
with the model loading.

## Regression check

- `dev-env/capturas/10-01/rodar.sh`, outside the build: the four pairs of client and server, the
  `initialize` by hand and the Inspector in both eras.
- From module 11 on, the integration tests with a real MCP client (lesson 11-08) and the catalog
  snapshot (lesson 11-09) run in the build, on the modern protocol.

## Lessons

- A default is a decision nobody made. A protocol version is written where both teams can read
  it.
- Moving one side alone only moves the failure: from the deploy, where someone sees it, to the
  first question of a policyholder.
- The legacy client fails at start and the modern client at first use. A server that is down or
  on another protocol is found by the first policyholder, until something asks the servers before
  the assistant takes questions.
- The error a client shows may be the only diagnostic it has; the modern server of Spring AI
  does not name the versions in the error a legacy client receives, as the spec asks.
