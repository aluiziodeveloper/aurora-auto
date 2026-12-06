# INC-16: The claim nobody knew where it stalled

- **Date:** 2026-12-06
- **Module:** 16, observability, cost and audit
- **Status:** Resolved. A tool call leaves a line in the log when it starts and when it ends, with
  the conversation and the trace. The turn is a trace across the assistance and the back office,
  and each MCP server keeps who called it (ADR 0015). The HTTP clients still have no timeouts
  (module 18).
- **Reproduction:**
  - lesson 16-01: a probe outside the repository, on the assistance of tag `aula-15-15`, with the
    beans of the application, `qwen3:8b` and the claims API replaced by a server of the probe that
    holds the answer;
  - lesson 16-09: the same probe, measured again, on the assistance of `main` after tag
    `aula-16-08`.

## Summary

On a Monday morning, a policyholder opened the chat of the Aurora to report a claim. They wrote
the policy, the plate, the date and that the car could be driven, and waited. After some minutes
they wrote again, then called. The attendant asked the team on call where the conversation was
stuck: in the model, in the back office, at a partner? The team took the morning to answer. The
answer came from neither the log nor the audit, but from someone who thought of asking for a
thread dump.

Nothing decided wrong. The back office held the notice, and the Aurora had no signal that said so.

## Impact

Reproduced on 2026-12-06 on the assistance of tag `aula-15-15`, twice with the same path.

- **The model:** the first call took 12,6 s and 11,2 s, and asked `reportClaim`. The notice
  reached the back office half a second later, and the back office held it for 60 s.
- **The log at 60 s:** 5 lines, all about MCP servers out of reach. The notice agent uses none of
  them, and a reader of that log would chase them.
- **The session:** the two messages, and no `TOOL_INVOKED`. The audit of RN13 wrote the call when
  it returned.
- **The back office:** the `POST /claims` carried 7 headers, none to tie it to a conversation.
- **The stack:** only the stack of the thread of the turn said where it was:
  `HttpClaimNotices.report`.
- **The end:** the turn took 80,7 s and 79,5 s, about 20 s of them in the model. After the
  answer, the log had no new line.

## Cause

- **Nothing was logged while it happened.** The assistance had no log line of its own: not when a
  tool started, not when it ended, not how long a turn took.
- **The audit was written after the fact.** `ToolInvoked` is right to say who did what, once it is
  done. It cannot say what is running now.
- **No correlation crossed the boundary.** The request to the back office carried no trace, and the
  log carried no conversation: two lines of two services, in the same minute, could not be joined.
- **What Spring AI already observed went nowhere.** Spring AI observes the `ChatClient`, the
  advisors, the model and the tools, but the application had no `ObservationRegistry`. The HTTP
  client had no observation at all.

## Fix

- The assistance and the back office are instrumented by configuration. The turn, the tool, the
  `POST /claims` and the back office are one trace, with the `traceparent` across, and the content
  of the turn stays out (ADR 0015, decision 1).
- The stack runs in its profile, and the turn of INC-16 is found in Tempo by its conversation, with
  the 30 s of the back office inside it (decisions 2, 3).
- Each tool call leaves a line when it starts and another when it ends, in JSON, with the
  conversation, `traceId` and `spanId` (decision 4).
- Each MCP server writes who called it, for whom, with which scopes, before the tool runs
  (decision 5). A turn that spends the budget is counted and named in the log (decision 6).

At the end of the module (2026-12-06 UTC), the probe of 16-01 ran again, unchanged, on the
assistance of `main` after tag `aula-16-08`. The two runs gave the same result, apart from ids,
times and one word of the answer:

- **During the wait:** 60 s into it, the log had 6 lines: the 5 of 16-01 and `Tool calls started:
  [reportClaim]`.
- **After the answer:** `Tool calls ended in 60089 ms: [reportClaim ANSWERED]` (60063 ms in the
  second run).
- **The session:** the same events, with `TOKENS` at the end.
- **No traceparent:** the probe is a test, and Boot leaves tracing off in tests without
  `@AutoConfigureTracing`. The application traces the request: `TurnTraceTest` checks the
  `traceparent` at the back office.

## Regression check

- `TurnLogTest`: the line of the start of the tool is in the log when the notice reaches the back
  office; each line carries the conversation and the trace, and none what the policyholder wrote.
- `TurnTraceTest`: the turn, the tool and the `POST /claims` in one trace, the `traceparent` at the
  back office, no personal data in the spans.
- `ClaimsApiTraceIT`: the back office continues the trace of the header.
- `ObservabilityStackTest`: the stack in its profile, on pinned images, with one published port and
  the export off in `dev`.
- `McpAuditTrailTest`: each call served is in the trail before the tool runs, with the subject and
  the actor.
- `ConversationCostTest`: the turn measured with no conversation in the metric, and the turn that
  spends the budget counted once and logged with its conversation.

## Lessons

- **An audit and a log answer different questions.** The audit says what was done, once it is done.
  The log says what is happening, while it happens. INC-16 had the first and needed the second.
- **A signal is only as useful as its key.** The conversation in the log, the trace and the session
  is what lets someone go from one to the other. A metric cannot carry it, and the log line names
  what the metric counts.
- **Each signal has a time.** A trace leaves when it ends, so a stuck turn is in the log, not yet
  in Tempo.
- **Instrumentation that carries the content of a turn moves personal data to another store.** The
  content stays off, and tests check it.
