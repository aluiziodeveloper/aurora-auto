# ADR 0007: Tool design

- **Status:** Accepted
- **Date:** 2026-12-02
- **Module:** 08, Tool calling and tool design

## Context

At the end of module 07 the assistant remembered the conversation and knew nothing of the
policy: the facts of the claim had to come from the data of the Aurora. In INC-08 the first
version of the tools answered an open question about a policy that has collision with "it has no
coverage at all": the coverage was free text, and the model sent the whole list of the
description as the argument; with an `enum`, it made the five right calls and still denied
collision, because a result of `{"covered": true}` does not say which coverage it is about.
Module 08 gives the assistant tools that read the policy and one that acts, the authorization of
a repair. This record keeps the decisions on the size of a tool, what the model reads of it, what
it reads when something goes wrong, how far a turn may go, who decides above the approval limit,
and what is kept of every call.

## Decision

1. **A tool is the size of a use case: one question or one request of the policyholder, never
   the aggregate.** `checkCoverage` (does the policy have this coverage today, and the
   deductible), `listCoverages` (which coverages it has) and `authorizeRepair` (authorize the
   repair of an estimate). Each calls a use case of the assistant through a port; the result says
   what it is about, the policy and the coverage named. The policy is read in the same process
   (D49) and the repair estimates through the claims API of the back office (D55). The MCP client
   of module 12 replaces the adapter of the policy; the repair estimates stay on the claims API.
2. **The descriptions are in Portuguese and say when to use each tool and what each status
   means, with no example number.** The prompt does not name the tools. `CoverageToolTest`
   checks the descriptions of the tools of the policy.
3. **An expected error is an answer.** It reaches the model as `ToolResult.Problem`: what
   happened and what to do, in Portuguese, with no class name and no number to copy. A failure
   before the method or an unexpected one goes through `ToolProblems`, the
   `ToolExecutionExceptionProcessor` of the application, which keeps the exception in the log.
   The schema of the coverage has `OTHER`, for the question that fits no coverage of the list,
   and prompt `v6` tells the model to follow the instruction in its own words.
4. **A turn has a limit of calls, and a conversation a budget of tokens (RN14).** 5 calls per
   tool and 6 in all, in `spring.ai.tools.limits`, with `throw`; a turn past it goes to a person
   (`Answer.HAND_OFF`), and `ToolCallLimitProblems` replaces the fixed message of the limit. A
   conversation may spend 60,000 tokens (`TokenBudget`), counted as `TOKENS` events of its
   session by `TokenUsageAdvisor`, every round of the tool loop included.
5. **The model gets the whole catalog.** The tool search of Spring AI 2.1 stays off, and so do
   the decision models (`spring.ai.model.decision: none`). `ToolSearchCheck` stays in the
   repository, to measure again when the catalog changes; when it grows, each agent of module 12
   gets only the tools of its work.
6. **The agent asks; the approval limit says who answers (RN02).** `ApprovalLimit`, in the claims
   domain, decides who authorizes an estimate (R$ 5,000, D28), and the claims API shows it.
   `authorizeRepair` has no `requiresConfirmation`, because the confirmation policies only add
   up; `ApprovalLimitConfirmation`, a `ToolCallConfirmationPolicy` bean, reads only which estimate
   the model named and asks who authorizes it. A pause becomes `Answer.WITH_ADJUSTER`, with and
   without streaming, and `SessionPausedCalls` answers the call in the session with a problem in
   Portuguese. Keeping the call for the adjuster to decide, once, is module 15.
7. **Every tool call becomes a `ToolInvoked` (RN13).** `AuditedToolCalls` wraps the
   `ToolCallingManager`, the one place that sees every call, also the ones that did not run: the
   one past the limit and the one that waits for an adjuster. The event carries the conversation,
   the call id, the tool, the arguments, the outcome, the text the model read and the moment;
   `SessionToolAudit` keeps it as a `TOOL_INVOKED` event of the session, out of the prompt.

Across decisions 3, 4 and 6 runs one rule: **nothing reaches the model that nobody wrote for
it.** Three fixed texts of the framework and the libraries reached it, in English, and were
replaced by a problem of the Aurora: the message of a domain exception, the message of the limit,
and the result the session writes for a call that never got one. A fourth, the default denial of
a confirmation, was measured in lesson 08-09; the Aurora denies nothing yet, and in module 15 the
decision of the adjuster comes back as data of the back office, so this denial is not used.

## Measurements

Taken in the module 08 lessons, in the `dev` container (JDK 25.0.4.1), with the Ollama 0.40.16 of
the compose on 4 CPUs, `qwen3:8b` at temperature 0.

| What | Result | Lesson, date |
|---|---|---|
| The coverage as free text, the open question | One call with the whole list as the argument; "não possui nenhuma cobertura ativa" | 08-01, 2026-11-30 |
| The coverage as an `enum`, the open question | 5 calls in one request, 49.9 s; collision denied, the only coverage of the policy | 08-01, 2026-11-30 |
| A loop of forty calls | Not reproduced in nine attempts: at most 5 calls | 08-01, 2026-11-30 |
| The `ChatModel` alone, and through the `ChatClient` | 0 calls run; 2 rounds inside the loop, 277 and 339 tokens, 616 outside | 08-02, 2026-11-30 |
| `getPolicy`, the aggregate as a tool | A policy past its period "covers collision", in three rounds | 08-04, 2026-11-30 |
| `checkCoverage` and `listCoverages` | One call per question | 08-04, 2026-11-30 |
| Four versions of the descriptions, nine questions | 8, 9, 8 and 9 of 9; the English one took the example number for a question with none | 08-05, 2026-11-30 |
| The default exception processor | The model read an exception with an example number, a `NullPointerException` and a Jackson message | 08-06, 2026-11-30 |
| "Cobre enchente?" with no `OTHER` | `FIRE`, and "covers flood" on a policy with fire | 08-06, 2026-11-30 |
| The descriptions of 08-06, ten questions | 9 of 10 in three rounds; the third party with no call | 08-06, 2026-11-30 |
| The default limits, a model that insists | 40 calls, and "Tool call limit (40) exceeded..." to the policyholder | 08-07, 2026-11-30 |
| Twelve questions in one conversation | 33,726 tokens, 2,810 a turn | 08-07, 2026-11-30 |
| The catalog of 16 tools, ten questions | 10 of 10, 33,899 tokens, 258 s, against 9 of 10, 17,011 and 221 s with two | 08-08, 2026-11-30 |
| Tool search, regex index | 8 of 10, 33,920 tokens, 618 s: 10 of the 16 tools on every search | 08-08, 2026-11-30 |
| Tool search, decision index | 1 of 10: no tool found, and the model answered without one | 08-08, 2026-11-30 |
| A confirmation, in `jshell` | 0 calls run; empty `content()`; the default denial read as "check the limit of the indemnity"; the same pause approved after two denials | 08-09, 2026-12-01 |
| `authorizeRepair` with no policy, R$ 7,800 | "O reparo de R$ 7.800,00 está autorizado.", and authorized | 08-10, 2026-12-02 |
| The next turn after a pause | "No result was recorded for this tool call." in the request, until `SessionPausedCalls` | 08-10, 2026-12-02 |
| Three turns on the Ollama | R$ 3,200 authorized; R$ 7,800 with the adjuster; "está com um regulador da Aurora, que ainda não decidiu" | 08-10, 2026-12-02 |
| The audit before the decorator | No event; then no event for the pause and for the call past the limit | 08-11, 2026-12-02 |
| The questions of INC-08, through the whole assistant | See INC-08: each one right, with one call | 08-12, 2026-12-02 |

## Alternatives rejected

- **The aggregate as a tool (`getPolicy`).** The rule of the period went to the model, and the
  model got it wrong (lesson 08-04).
- **Descriptions in English, or with an example number.** The English version saves 71 tokens a
  request and took the example for the policyholder's number (lesson 08-05).
- **The default exception processor of Spring AI.** It hands the model the message of the
  exception (lesson 08-06).
- **The default limits, 40 per tool and 150 in all.** A turn that insists costs forty calls before
  it stops (lesson 08-07).
- **Tool search.** With the words of one domain the regex index does not tell the tools apart, and
  the small decision model found none (lesson 08-08).
- **`requiresConfirmation` on `authorizeRepair`.** The policies only add up: every repair would
  stop, also the one of R$ 300.
- **The amount the model wrote as the amount of the approval limit.** The policy cannot know if it
  was copied right (lesson 08-09).
- **Wrapping each `ToolCallback`, or an advisor, for the audit.** Neither sees the call that waits
  for a person, nor the call id (lesson 08-11).

## Consequences

- The assistant reads the policy and authorizes repairs up to the limit; it never approves above
  it, and every call leaves a trail in the session of the conversation.
- Between the policy checking the amount and the adjuster deciding, an open estimate can be
  revised (RN11): the call waits on an estimate nobody locked. Locking it and deciding once is
  module 15 (15-09).
- The part of RN02 that says "if the inspection agrees" is not in the use case yet, and the route
  that authorizes an estimate does not check RN02: who may call it is a threat of module 13 (T06).
- In `ToolInvoked`, "who" is the conversation and the scopes are empty; who called, with which
  scopes, reaches the audit trail of module 16. The trail
  lives in the session; outside the conversation, with durable delivery, it is module 16. The
  event is written on the thread of the call.
- Every request carries the schemas of the whole catalog; the catalog of 16 doubled the prompt
  tokens of the ten questions of `ToolDescriptionsCheck` (lessons 08-05 and 08-06; lesson 08-08).
- The checks on the model stay outside the build (`ToolDescriptionsCheck`, `ToolErrorsCheck`,
  `TokenBudgetCheck`, `ToolSearchCheck`, `RepairApprovalCheck`, `Inc08Check`) and take minutes.
  Their verdicts move with the context: the third party went with no call in
  `ToolDescriptionsCheck` (lesson 08-06) and in `TokenBudgetCheck` (lesson 08-07), and with the
  right call through the whole assistant (lesson 08-12). Measuring in volume is module 17.
