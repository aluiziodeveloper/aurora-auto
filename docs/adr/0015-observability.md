# ADR 0015: Observability, cost and audit

- **Status:** Accepted
- **Date:** 2026-12-06
- **Module:** 16, observability, cost and audit
- **Extends:** ADR 0012, with the audit trail on the MCP servers (T07) and a database each server
  needs to start; and the decisions of RN13 (lesson 08-11) and RN14 (lesson 08-07), which stay

## Context

Module 16 opened with INC-16, which had no wrong decision: a conversation of a notice waited, and
nothing said where. On the assistance of tag `aula-15-15`, with `qwen3:8b` and the log at `INFO`,
the claims API held the notice. Sixty seconds into the wait, the log of the assistance had five
lines, all about MCP servers out of reach. The session had two messages: the `TOOL_INVOKED` of
RN13 is written when the call returns. The `POST /claims` carried no header of correlation. Only
the stack of the thread of the turn said where it was. After the answer, the log had no new line.

The module had to answer four questions:

- Where did the time of a turn go, across the assistance, the model and the back office?
- What is running now, and for which conversation?
- Who called each tool, for whom, and with which scopes?
- What does a conversation cost, and who knows when it runs out of budget?

And the answer could not carry the personal data of the policyholder to a trace, a metric or a
log (RNF03).

## Decision

1. **The applications are instrumented by configuration, and the content of a turn stays out of
   the signals.** The assistance and the back office take `spring-boot-starter-opentelemetry`, with
   no production code:
   - every turn is sampled;
   - the service has its name;
   - the OTLP exporters of traces and metrics are ready and off (`AURORA_OTLP_EXPORT`,
     `AURORA_OTLP_URL`).

   The starter brings the observation module of Boot, which observes the `RestClient`: the
   `POST /claims` becomes a span, and the back office continues the trace of the `traceparent`.
   The prompt, the completion and the arguments of a tool are written `false` in the
   configuration, though it is the default. With `include-content: true`, the span of the tool
   carries the policy number. Tests read the spans in memory (`@AutoConfigureTracing`,
   `InMemorySpanExporter`) (D126).
2. **The stack is part of the compose, in its own profile, with one address for the
   applications.**
   - The profile `observability` holds an OpenTelemetry Collector, Tempo, Prometheus (OTLP
     receiver, no scrape) and Grafana, each on a pinned image.
   - The collector is the only address the applications know.
   - There are no data volumes, and only Grafana publishes a port, on `127.0.0.1`.
   - `dev` knows the collector and never turns the export on. With the export on and no
     collector, a test that reads the spans in memory found none (D127).
3. **The trace says where the time went, after the turn; it does not say what is stuck now.** A
   trace is exported when its spans end, and the conversation is in the root span, the last to end.
   - Found by the conversation, with TraceQL, the trace of INC-16 shows the 30 s of the back office
     inside the turn.
   - While the turn waits, Tempo has nothing of it (D128).
4. **Tool calls leave a line when they start and another when they end, with the conversation and
   the trace.**
   - `AuditedToolCalls` logs the names of the tools before the calls, and the time and the outcome
     of each in a `finally`.
   - The conversation goes in the MDC while the calls run.
   - The console writes JSON in the Elastic Common Schema (`logging.structured.format.console:
     ecs`), with `traceId` and `spanId` from Micrometer Tracing.
   - No argument and no result goes to the log (RNF03).
   - Tests keep the text lines of `logback-test.xml` (D129).
5. **The audit trail of RN13 is on the MCP servers, where the token is checked.** `McpAuditTrail`,
   in `mcp-resource-server`, writes a line in the table `mcp_call` of the database of the server
   for each call it serves:
   - the server, the method and the name;
   - the subject of the token, and the actor when someone acts for them (RFC 8693);
   - the scopes and the time.

   The line is written after the authorization and before the tool runs. The status of the answer
   comes when the chain returns, and a line with no status is a call that did not end. With no
   database, a server does not start. The arguments stay out, and so do the requests Spring
   Security refuses. The `ToolInvoked` of the session keeps what the model asked and read (D130).
6. **The cost of a turn is measured, the conversation is not a tag, and the turn that spends the
   budget is named in the log.**
   - Each turn keeps what went into the model and what came out, apart (`TokenUsage`, in the
     `TOKENS` events of the session).
   - `aurora.turn.tokens` measures each turn by `type`, the rounds of the tool loop added up.
   - The turn that spends the budget is counted in `aurora.token.budget.spent`, and logs a warning
     with its conversation in the MDC.

   The metric says how many, the log says which, and the session says how much (D131).

## Measurements

Taken in the module 16 lessons, in the `dev` container of the compose of the Aurora (Spring Boot
4.2, Spring AI 2.1.0, Spring Security 7.2, Java 25; OpenTelemetry Collector 0.166.0, Tempo 3.1.1,
Prometheus v3.16.0, Grafana 13.3.2); the model runs with `qwen3:8b` of the Ollama of the compose,
temperature 0, seed 42.

| What | Result | Lesson, date |
|---|---|---|
| INC-16 on the assistance of tag `aula-15-15`, the claims API held by a server of the probe | 60 s into the wait: 5 lines of log, all of MCP servers out of reach; 2 events in the session; no header of correlation; the stack in `HttpClaimNotices.report`; turn of 80,7 and 79,5 s; no line after the answer; two runs | 16-01, 2026-12-06 |
| What Spring AI observes with no instrumentation | No `ObservationRegistry`, no observation; with a registry of the probe, 15 observations, the conversation as a high-cardinality key, no observation of `POST /claims`, no `traceparent` | 16-02, 2026-12-06 |
| The starter of OpenTelemetry | 18 spans in one trace, the 15 of 16-02 plus three `http post`; `traceparent` at the back office; with `include-content: true`, the policy number in the span of the tool | 16-03, 2026-12-06 |
| The turn exported to the stack | 18 spans in Tempo by the id of the `traceparent`; 97 metric names in Prometheus, `gen_ai_client_token_usage` with 1.890 in and 87 out, no conversation among the labels | 16-04, 2026-12-06 |
| INC-16 on the real back office, held 30 s | The span of the back office with 30.398, 30.378 and 30.362 ms in turns of 52,0, 51,7 and 50,5 s; found by the conversation only 8 s after the root span ended | 16-05, 2026-12-06 |
| INC-16 with the structured log, held 30 s | `Tool calls started: [reportClaim]` in the log from the start of the wait, with `traceId`, `spanId` and `conversation`; Tempo empty until the turn ended; the end line with 31.925 ms | 16-06, 2026-12-06 |
| The audit trail on the real policy server, with the real authorization server | 8 calls, 6 lines: Maria with the actor `aurora-assistance`, the assistance, the adjuster; the two 401 not in the trail; status 200 also for answers with `problem` | 16-07, 2026-12-06 |
| A conversation with a budget of 8.000 tokens | Turns of 1.758/17, 3.725/87 and 4.072/87 tokens in/out; the third went from 5.587 to 9.746; turns 4 and 5 handed off in 2 and 1 ms; the same sums in Prometheus, labels `job` and `type`; the warning with the conversation | 16-08, 2026-12-06 |
| INC-16 again, with the probe of 16-01 unchanged, on the assistance as module 16 leaves it | 60 s into the wait, 6 lines of log: the 5 of 16-01 and `Tool calls started: [reportClaim]`; after the answer, `Tool calls ended in 60089 ms: [reportClaim ANSWERED]` (60063 ms in the second run); the session with `TOKENS` at the end; no `traceparent`, as the probe is a test without `@AutoConfigureTracing`; two runs alike | 16-09, 2026-12-06 |

## Alternatives rejected

- **Instrumentation in the code of each adapter.** The starter observes the `RestClient`, the
  `ChatClient` and the tools with no line of production code (lesson 16-03).
- **The prompt and the completion in the spans.** The policy number reached the span of the tool
  (lesson 16-03).
- **The export on in `dev`.** The tests run there, and with no collector a test that reads the spans
  found none (lesson 16-03).
- **Anonymous Grafana.** Admin and `viewers_can_edit` are deprecated in Grafana 13, and a Viewer
  has no Explore (lesson 16-04).
- **The trace as the answer to what is stuck.** The root span carries the conversation and ends
  last (lesson 16-05).
- **The arguments of a tool in the log line.** They carry the policy number and the plate (lesson
  16-06).
- **The trail only in the assistance.** Whoever asks would record itself, and the assistance does not
  check tokens (lesson 16-07).
- **The trail filter as a bean, or before the authentication.** As a bean, Spring Boot registers it
  in front of the chain too; before the authentication, it knows nobody (lesson 16-07).
- **The conversation as a tag of a metric.** One series for each conversation, without end (lesson
  16-08).

## Consequences

- **Four questions, four places.** "Is something stuck now" is the log. "Where did the time go"
  is the trace, after the turn. "Who called" is the trail of the server. "How much" is the
  session, with the metric for the whole Aurora.
- **Two keys.** The conversation joins the log, the trace and the session. The trail of a server
  knows the subject and the actor, not the conversation: a call is matched by the policyholder and
  the time.
- **Outside the trail:**
  - the requests Spring Security refuses;
  - the outcome of the business: a status 200 can carry a problem;
  - the status itself for a moment, as it comes after the answer has left (a test caught it in the
    CI of lesson 16-08).
- **Outside the budget:**
  - the summary of a compaction, which calls the model outside the `ChatClient`;
  - a turn that passes the budget while it runs, as the third turn of 16-08 did by 1.746 tokens.
- **No price.** The local model has no price per token; with a provider, the cost is input and
  output times its prices, and the split is what makes it computable.
- **Logs stay on the console.** They do not go to the stack: the OTLP export of logs stays off, and
  a store of logs is for module 18.
- **For module 18:**
  - the HTTP clients of the assistance still have no timeouts;
  - Grafana keeps its default login, on `127.0.0.1` only (T26).
