# ADR 0014: Multi-agent orchestration

- **Status:** Accepted
- **Date:** 2026-12-05
- **Module:** 15, multi-agent orchestration
- **Extends:** ADR 0012, with the A2A agent of the shop as a resource server of the issuer of the
  Aurora and the scope `repair-shop.estimate.revise` for `aurora-assistance`

## Context

Module 15 opened with INC-15, which had no attack and no model: on the back office of tag
`aula-14-12`, a completed inspection (R$ 47.300,00 on a car worth R$ 58.400,00) adjusted the claim
in the same call, by the listener of `InspectionCompleted`, and the claim became a total loss of
R$ 58.400,00. No person decided, against RN02. The fraud signals of RN16 existed (`ScreenClaim`,
05-07) and no flow called them; called by hand afterwards, they marked `EARLY_NOTICE`, a policy of
three days, and the claim stayed a total loss.

The module had to answer three questions on the flow of a claim. Who does each step: one agent,
several, or code. Where a person decides, and how that decision survives a restart. And how the
Aurora talks to an agent of another company, the shop, that it does not see inside.

## Decision

1. **Several agents only where the division isolates something; the coordinator of a claim is
   code.** Measured in 15-02 with the analysis of the claim of INC-15: the flow in code took 1 call,
   a model as coordinator took 10 and lost numbers, and the supervisor of LangChain4j took 13 and
   did not send the claim to the adjuster. `AnalyzeClaim`, in the assistance, asks the four parts
   (`ClaimPart`: coverage, inspection, fraud, assistance) of four specialists behind the port
   `Specialist`, gives each the findings of the parts before it, and decides the next step by a
   rule of the domain (`ClaimAnalysis.NextStep`): a total loss or a reason for review go to the
   adjuster (D110, D111).
2. **A specialist is an agent only if it has something to read; the facts are what the tools
   answered.** Coverage and inspection are `ChatClientSpecialist`, each with its prompt and only
   the tools of its part, all of them required; fraud and assistance are rules
   (`ReviewReasonsSpecialist`, `VehicleConditionSpecialist`), because the model does not judge
   fraud (RN16). `ChatClientSpecialist` wraps each tool in a `Recorded` that keeps its answer; the
   model writes only the summary, and no number of a finding comes from its text (D112).
3. **The parts go in waves, on virtual threads, with one deadline for the whole analysis.** The
   parts whose needs are already found go together to `invokeAll` (fan-out), and the findings come
   back in the order of the flow (fan-in). What a part needs is of the domain (`ClaimPart.needs()`:
   the inspection needs the coverage, for the value of the car). What passes the deadline
   (`PT2M`) is cancelled and becomes `SpecialistTimedOut`; a part whose need failed is not asked
   (D114).
4. **The handoff between agents is asked by the model and made by the code.** Each agent has only
   its own handoff tool (`HandoffTools`), with `returnDirect`; `AttendConversation` passes the
   conversation, the other agent answers the same message in the same turn, and the agent that
   attends stays in the session (`HANDOFF`). One handoff a turn, and one session for both agents,
   so the budget of RN14, the audit and the claim of the conversation stay by the id of the session
   (D113).
5. **The rules of the claim run inside the flow, and a person decides what RN02 reserves.** The
   screening of RN16 runs inside the adjustment (`AdjustClaim` calls `ScreenClaim` before the
   arrow), and a marked claim does not leave `InAdjustment` (`Claim.adjust`). The adjustment only
   proposes a total loss (`TotalLossProposed`, not paid); the adjuster declares it once
   (`DeclareTotalLoss`, `POST /claims/{id}/total-loss-declaration`, 409 the second time) (D115,
   D118).
6. **A decision of a person waits in the business, not in the turn of the conversation.** A repair
   above the limit of RN02 parks the estimate in the back office (`AwaitingAdjuster`, saved in
   Postgres, locked against revision, RN11); the adjuster decides it once, by its id, on any
   instance; the next turn of the conversation starts with that decision as the answer of
   `authorizeRepair`, once (`AdjusterRequests`, `PausedCalls.beforeTurn`, `ADJUSTER_DECISION`).
   The two pauses of the Aurora are the business (the claim, the estimate) and the conversation,
   and only the business survives a restart (D116, D117).
7. **The Aurora talks A2A to the agent of the shop with the request whole, the items as data and
   its own deadline.** Each request carries the claim, the plate and the ceiling, structured, with
   no memory on the shop; the Aurora adds up the items and never reads the total the shop writes
   (RN15); it asks with `returnImmediately` and reads the task with `GetTask` until its own
   deadline. The revision is asked by the rule, never by the model: the estimate above the
   inspection of the claim of the conversation goes to the shop with the inspection as the ceiling
   (`ShopEstimates`), and what the shop does not give goes to the adjuster as data (`ShopQuote`)
   (D119, D121).
8. **The agent of the shop is a resource server of the issuer of the Aurora, and each task belongs
   to whoever created it.** The card is public and declares `Bearer` (JWT) in the JSON of the
   protocol; the rest asks for `SCOPE_repair-shop.estimate.revise` and a token whose audience is
   the address of the shop. `TaskOwners` keeps each task to the `sub` that created it. The Aurora
   asks for the token by `client_credentials` with the shop as the `resource`
   (`PartnerAgentToken`), and with no token the shop is not asked. This is the one partner that
   gets a token of the Aurora: the MCP partners still get none (D95, D119, D122).

## Measurements

Taken in the module 15 lessons, in the `dev` container of the compose of the Aurora (Spring AI
2.1.0, `a2a-java-sdk` 1.4.0.Final, `spring-ai-a2a-server` 0.4.0, Spring Security and Spring
Authorization Server 7.2, Java 25); the model runs with `qwen3:8b` of the Ollama of the compose,
temperature 0, seed 42, twice.

| What | Result | Lesson, date |
|---|---|---|
| INC-15 on the back office of tag `aula-14-12`, with the beans of the application and a Postgres of Testcontainers | The inspection completed and the claim a total loss of R$ 58.400,00 in the same call, no person and no review reason; `ScreenClaim` by hand afterwards, `EARLY_NOTICE`, the claim still a total loss; two runs alike | 15-01, 2026-12-05 |
| The analysis of that claim in three shapes, short parts | Flow in code: 1 call, 547 tokens, 24 s; one agent: 3 calls, 2.272 tokens; a model as coordinator: 10 calls, about 4.100 tokens, 132 to 143 s, and the inspection said "total loss" with no value of the car; only the single agent brought both numbers | 15-02, 2026-12-05 |
| The same analysis with the supervisor of LangChain4j | 13 calls, 7.840 tokens, 165 and 211 s; the answer did not send the claim to the adjuster | 15-02, 2026-12-05 |
| The coordinator with the four specialists | Four calls to the model, 83,5 s cold and 34,5 s warm, the same text in both runs, next step `ADJUSTER` | 15-04, 2026-12-05 |
| A conversation of four messages with the handoff | The notice reported in the fourth turn, with the plate unmasked for the tool and the tow; two runs with the same calls and texts | 15-05, 2026-12-05 |
| The waves on virtual threads | No gain on `qwen3:8b` on this machine: 31,5 s against 31,7 s; without the need of the inspection, 33,8 s | 15-06, 2026-12-05 |
| `Inc15IT`, the incident as a test | Failed on tag `aula-15-06` (no review reasons), passed with the screening inside the adjustment; the golden master of 980 cases unchanged | 15-07, 2026-12-05 |
| The pause of 08-10 across a restart | The session kept its 5 events and nothing to resume: the call above the limit was already answered with the problem of the Aurora | 15-08, 2026-12-05 |
| The parked estimate across two restarts | Before `beforeTurn`, the second JVM answered that it could not confirm, with the estimate `AUTHORIZED`; after: `AwaitingAdjuster` after the restart, a revision 409, the authorization 204 and then 409, and the answer that the repair is authorized; two runs | 15-09, 2026-12-05 |
| The agent of the shop of proof P10, by `curl` | The blocking `SendMessage` back `WORKING` in 30,5 s with no artifact; "Novo total: R$ 10.782,00", by the items R$ 8.242,00; `ListTasks` with no credential listed both tasks; `returnImmediately` in about 250 ms; two runs | 15-11, 2026-12-05 |
| The Aurora negotiating with the agent of Oficina Centro | Ceiling R$ 5.000,00, R$ 5.000,00; ceiling R$ 4.500,00, R$ 4.810,00; an unknown plate, rejected; the shop stopped, no revision; the task came back already completed, in 8 to 436 ms; two runs | 15-13, 2026-12-05 |
| The agent of the shop with no authentication | Every request 200, and another insurer read the task by the list and by REST | 15-14, 2026-12-05 |
| The agent of the shop authenticated, with the real authorization server | The card public; no token, 401; the token of the Aurora for the shop, the task completed; that token at the policy server, 401; the token of the policy server at the shop, 401; `oficina-centro` asking for the scope, `invalid_scope`; the adapter, R$ 4.810,00; two runs | 15-14, 2026-12-05 |
| INC-15 again, with the probe of 15-01 unchanged, on the back office as module 15 leaves it | The inspection completed and the claim `InAdjustment` with the estimate of R$ 47.300,00, marked `EARLY_NOTICE`; events `ClaimReported` and `MarkedForReview`, no total loss proposed or declared; two runs alike | 15-15, 2026-12-06 UTC |

## Alternatives rejected

- **A model as the coordinator, or the supervisor of LangChain4j.** More calls, numbers lost on the
  way, and the claim not sent to the adjuster (lesson 15-02).
- **One agent for the whole analysis.** It brought the facts, but its context grows each turn, in
  a flow INC-15 asks to be written down (lesson 15-02).
- **The four specialists as agents.** Fraud and assistance have nothing to read, and fraud by the
  model goes against RN16 (lesson 15-04).
- **The facts taken from the text of the model.** A copied number can be wrong (lesson 15-02).
- **A session per agent.** It would split the budget of RN14, the audit and the claim of the
  conversation (lesson 15-05).
- **`StructuredTaskScope`.** Still a preview in Java 25 (lesson 15-06).
- **The screening in the listener, or asked by the coordinator.** Other paths to the adjustment
  would skip it, or it would come late, only when someone asks for the analysis (lesson 15-07).
- **The pause in the turn of the conversation.** Proof P5 measured that a new text in a parked
  session refuses the pending call, and the session of 08-10 kept nothing to resume (lessons 15-08,
  15-09).
- **A session by `contextId` on the shop, the total read from the text, the blocking call.** Memory
  of a third party; the shop got the sum wrong in both runs; the blocking call came back `WORKING`
  with no answer (lesson 15-11).
- **A negotiation tool for the model.** The request would come from the model, not from the rule
  (lesson 15-13).
- **Authentication left for later.** The open `ListTasks` showed the negotiations of any client
  (lessons 15-11, 15-14).

## Consequences

- The model does not run the flow of a claim. It reads what an agent must read and writes a
  summary; the code decides the order, the next step and who decides. INC-15 needed no model, and
  its fix needed none either.
- What RN02 reserves for a person waits in the business, by id, saved; a restart loses nothing a
  person must decide. The pause of the turn is not durable, and a call cut between its effect and
  its record is for RNF06, with idempotency.
- The adjuster has one command for a proposed total loss, to declare it; refusing it, and the exit
  of a marked claim from the adjustment, have no command yet.
- Parallel waves gave no gain on one GPU; they pay when the specialists are slow on separate
  resources, and they cost a deadline and a cancellation that tests must cover.
- The loop of `GetTask` was never seen against a slow agent: the shop answered the task already
  completed. The deadline of the Aurora is tested only with a fake shop.
- Two defects of the libraries are worked around in the shop and named in its code: the
  `@PostConstruct` of `DefaultRequestHandler` erases the authorization provider set by the
  autoconfiguration (`AgentSecurity` sets it again), and the card goes out by Jackson, outside the
  JSON of the protocol (`AgentCardJson`). The mapper of the SDK breaks on an OAuth2 scheme with only
  `client_credentials`, so the card says `Bearer` and the description says the rest.
- The card is not signed, and the shop and the Aurora do not authenticate the channel with mTLS:
  left out of the course; module 18 records the missing TLS.
