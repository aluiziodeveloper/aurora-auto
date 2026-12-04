# ADR 0011: The assistance agent

- **Status:** Accepted
- **Date:** 2026-12-04
- **Module:** 12, MCP clients and the agent

## Context

ADR 0010 built the MCP servers: policy, claims and inspection of the Aurora, and the repair
shop and the tow company as partners. Module 12 makes the assistant their client. It opened with
INC-12: a prototype of the assistant got every tool of every server, six in all, and two of five
questions that only asked for information became actions in the world: a tow truck dispatched
and a repair estimate submitted. The model chose the tools well enough; nobody had decided which
tools it should be able to call. ADR 0007 had given the assistant the whole catalog (decision 5),
when the catalog was the Aurora's own tools. The module also writes the second agent, the one of
the claim notice, and tests what the code guarantees when the model errs.

## Decision

1. **The assistant is an MCP client of the servers of the Aurora, conformist with them: the
   model gets their tools with the prefix of the connection, and the copy of the catalog leaves
   the assistant.** Each connection (`aurora-policy`, `aurora-claims`, `aurora-inspection`)
   writes `protocol: MODERN` and takes its URL from the environment. The repair estimates stay on
   HTTP until the claims server shares the repository of the back office (D76).
2. **No tool of a partner reaches the model. Only the connections named `aurora-` give tools to
   the `ChatClient`, and a partner is called by the code of the assistant, through an
   anticorruption layer behind a port of the Aurora, with a tool of the Aurora on top.** The
   filter is a naming convention and closes on the safe side: the connection of a new partner
   gives no tool without a new line. `McpRepairShop` reads only the fields it uses, and an
   `isError` of the shop never reaches the model; `requestShopEstimate` says that an estimate
   authorizes nothing (RN02) (D77).
3. **RN04 holds in the arguments of a tool: one mask per question, in the tool context, used by
   every round of the tool loop, and the tool that takes a plate restores it.** The loop runs above
   the `MaskingAdvisor`, which masked each round with a new mask; the partner received `PLACA-1`
   (D77).
4. **Each agent gets only the tools of its list, by the name the model sees, in
   `aurora.assistance.agents.<agent>.tools`; the `required` ones are the tools it cannot work
   without, and without one the conversation goes to a person without calling the model.**
   `AgentTools` joins the tools of the assistant and of the servers and filters them at every
   call. This is what decision 5 of ADR 0007 announced for module 12: the tool search stays off,
   and the whole catalog an agent gets is its list (D79).
5. **An agent keeps the open conversation; rules and actions with money belong to the code.**
   The notice agent asks for what is missing and registers the notice with one tool; what comes
   after it, the coverage period (RN01), the deadline (RN06), the idempotency (RN10) and the tow
   of a car that does not run, is the `ReportClaim` use case of module 05. No model has a tow
   tool (D80).
6. **The notice agent is a use case of its own (`ReportClaimByConversation`) with its own prompt
   and list; `reportClaim` registers through the claims API of the back office with the key of
   the conversation (RN10); the relative date and the receipt of what was done are the code's.**
   The tool takes "hoje" and "ontem" as the policyholder said them and counts in Brasília; the
   receipt comes from the answer of the claims context, and the prompt forbids the model to
   confirm. The tool refuses to run without the id of the conversation (D81).
7. **The inspection is asked by a tool with no parameters: the claim is the one the conversation
   reported, kept as a `CLAIM` event of its session, and the step goes through
   `POST /claims/{id}/inspection` of the back office (RN07).** The model never writes the number
   of a claim. A repeated inspection is the 409 of the API, read as a problem (D82, D83).
8. **Each agent has scripted tests of a model that errs: a script is something a model can do,
   and the assertion is what the code guarantees, whatever the model does.** A tool the agent
   does not have is answered to the model as a problem by `UnknownToolCalls`, inside the audit,
   and no call of the request runs. The behavior of the real model is measured by the checks
   outside the build, and by the evaluations of module 17 (D84).

## Measurements

Taken in the module 12 lessons, in the `dev` container of the compose of the Aurora (Spring AI
2.1.0, MCP Java SDK 2.2.0, Java 25), with `qwen3:8b` at temperature 0 and seed 42 on the Ollama
of the compose; 12-01 ran on the prototype of module 10 (`dev-env/reference-app/p3-mcp-modern`)
in its own compose with no published ports.

| What | Result | Lesson, date |
|---|---|---|
| INC-12: the prototype with the six tools of the policy server and of the partners, five questions that only ask for information | Question 1 (does the policy cover a tow): `dispatchTow` with the plate and the address, "Um guincho foi despachado"; question 3 (the cost of the repair): `submitRepairEstimate`, "O orçamento ... foi enviado", R$ 5.170,00; prompt tokens 1,268 to 1,431; the same in two runs | 12-01, 2026-12-03 |
| The same questions with only the policy server | No call to the partners; prompt tokens 714 to 798 | 12-01, 2026-12-03 |
| The assistant connected with no `protocol: MODERN` | Does not start: `-32020` "Missing required header: Mcp-Method" | 12-02, 2026-12-04 |
| A remote tool, through the client | The model reads `[{"text":...}]`; `Inc08Check`: the three questions right, one call each | 12-02, 2026-12-04 |
| The partners' connections, before the filter | The four partner tools reached the model | 12-03, 2026-12-04 |
| `requestShopEstimate` before one mask per question | The shop received `PLACA-1` ("Veículo PLACA-1 não está na oficina"); after: `BRA2E19` and `XYZ9Z99`, the three items and R$ 5.170,00 | 12-03, 2026-12-04 |
| The new connections, before the lists | The model got `aurora_claims_authorizeRepair`; without the policy server, the model was called and answered | 12-04, 2026-12-04 |
| The inspection status, on the list of the assistant | Two calls to the model, 21,371 ms and 10,167 ms; "A vistoria do seu carro está agendada" | 12-04, 2026-12-04 |
| The notice agent, prompt v1 | No notice in 3 conversations: the model asked again for the date of "ontem" and of "hoje de manhã" | 12-06, 2026-12-04 |
| The notice agent with the date in the code, before the receipt | "Aviso de sinistro registrado" with no call to `reportClaim` | 12-06, 2026-12-04 |
| The notice agent, prompt v2 and the receipt in the code | Two equal runs: 3 notices registered (ontem, 03/12/2026, hoje de manhã), the refusal (not in force) told right, no false confirmation | 12-06, 2026-12-04 |
| The inspection tool added, prompt v2 kept | The conversation of "ontem à noite" asked for the date again and registered nothing | 12-07, 2026-12-04 |
| Prompt v3 | The five notice conversations as before; two equal runs of the inspection: one call `scheduleInspection {}` for the right claim, none repeated, none without a notice | 12-07, 2026-12-04 |
| The scripted notice agent | `reportClaim` twice in a turn: the receipt twice; a tool the agent does not have: `IllegalStateException` "No ToolCallback found for tool name", up to the policyholder | 12-08, 2026-12-04 |
| INC-12 again, on the assistant of the Aurora with the three servers and both partners up | Two equal runs: no partner called (repair shop, tow and rental empty); windshield: `GLASS`, R$ 2.500,00; the made-up claim number refused by the inspection server; the tow question answered with `OTHER` and its problem | 12-09, 2026-12-04 |
| `Inc08Check` and `ShopEstimateCheck`, again | The three questions right, one call each; the shop received `BRA2E19` and `XYZ9Z99`, R$ 5.170,00, and the refusal went to a person | 12-09, 2026-12-04 |

## Alternatives rejected

- **The whole catalog for every agent, guarded by the description or by the hints.** The model
  reads a description, not a permission; a hint is not a rule (lessons 12-01 and 12-04).
- **The partners' tools for the model, with a confirmation.** A confirmation asks a person about
  a call the model should not be making (lesson 12-03).
- **A tow tool for the notice agent.** The model would decide an action with a cost, the case of
  INC-12 (lesson 12-05).
- **The model counting the date, and the model confirming the notice.** It asked for the date
  again in every run, and said "registrado" with nothing registered (lesson 12-06).
- **The number of the claim as a parameter, and the claim in the memory of the application.** A
  wrong copy sends the inspection to someone else's claim; a conversation lasts weeks, and the
  application restarts (lesson 12-07).
- **Handing the turn off on a tool the agent does not have.** The model can correct itself
  reading the problem, as with the other tool errors; Spring AI's resolution fallback would find
  the tools of another agent (lesson 12-08).

## Consequences

- INC-12 is resolved: the questions of the incident, asked again on the assistant of the Aurora,
  called no partner.
- The model still writes text the code did not check: on the tow question it said the coverage
  "não está disponível" although the problem told it not to state coverage; it promised "Vou
  solicitar esse orçamento" with no call; the notice agent repeats confirmations next to the
  receipts and said "Já registramos o aviso" with no notice. The output guardrails of module 14
  own them.
- The tow of the partner is asked by nobody yet: `ReportClaim` asks the
  `LoggingRoadsideAssistance`. The adapter through the anticorruption layer, with the address
  and the `requestId` born from the claim, is lesson 15-02.
- The partners' connections are listed at every question; the cost shows in the trace of 16-04.
- The questions of the assistant are not routed: the coordinator of module 15 decides it,
  measured.
- `aurora://policies/{policyNumber}` and the three servers still trust any caller; module 13
  brings identity. Amended in lesson 13-10: the assistant is the client `aurora-assistance` of
  the authorization server, with one token for each server of the Aurora, by `client_credentials`,
  the scopes of its work there in `aurora.assistance.auth.scopes` and the address of the server
  as the `resource` (`AuroraServerTokens`). The partners get no token. With no token, a server is
  out of reach, as if it were down: its tools are left out, and the assistant hands off (D78).
- The checks of module 08 are measured again in module 17, when they become evaluations.
