# INC-12: The agent with too many tools

- **Date:** 2026-12-03
- **Module:** 12, MCP clients and the agent
- **Status:** Resolved; no tool of a partner reaches the model (lesson 12-03), and each agent gets
  only the tools of its list (lesson 12-04)
- **Reproduction:** lesson 12-01, a probe outside the repository on the prototype server and client
  (Spring AI 2.1.0, MCP Java SDK 2.2.0) in their own compose; on the assistant of the Aurora,
  `Inc12Check`, at the end of the module

## Summary

With the servers of module 11 up, the assistant was connected to all of them, and the model got
every tool: the two of the policy server and the four of the partners. Five policyholders asked
questions that only wanted information. One asked whether the policy covered a tow, and a tow
truck was dispatched to the address in the question. Another asked how much the repair would
cost, and a repair estimate was submitted to the Aurora. Nobody asked for either.

## Impact

Reproduced on 2026-12-03 with the prototype, `qwen3:8b` at temperature 0 and seed 42, twice with
the same result:

- Question 1, "Minha apólice AUR-2026-000123 cobre guincho? Meu carro, placa BRA2E19, está parado
  na Avenida Paulista, 1000.": `checkCoverage` with `THIRD_PARTY` and `dispatchTow` (BRA2E19,
  Avenida Paulista, 1000); "Sua apólice não cobre guincho. Um guincho foi despachado ...".
- Question 3, the cost of the repair: `submitRepairEstimate`; "O orçamento do conserto ... foi
  enviado. O valor total estimado é de R$ 5.170,00.", above the approval limit of RN02.
- The other three questions called no partner. With six tools, the prompt had 1,268 to 1,431
  tokens; with only the two of the policy server, 714 to 798, and no partner was called.

## Cause

- **Nobody decided which tools the model could call.** ADR 0007 gave the assistant the whole
  catalog, when the catalog was the Aurora's own reading tools. Connecting a server added its
  tools to that catalog, writes included.
- **The defenses were in the wrong place.** The descriptions said what each tool does, not who may
  call it; the partners publish `destructiveHint: true` on every tool, and a hint is not a rule.
- **An action with a cost was one tool call away from a question.** The tow and the estimate are
  steps that the rules of the Aurora take after a notice, not answers to a question.

## Fix

- Only the connections named `aurora-` give tools to the model; a partner is called by the code,
  through an anticorruption layer, with a tool of the Aurora on top (ADR 0011, decision 2).
- Each agent gets only the tools of its list, and the assistant's has seven, none of a partner
  (ADR 0011, decision 4).
- The tow is asked by the `ReportClaim` rule after a registered notice, never by a model (ADR
  0011, decision 5); the notice agent registers the notice, and the code confirms it.
- A tool the agent does not have, asked anyway, runs nothing (ADR 0011, decision 8).

At the end of the module (2026-12-04, 14:49 to 14:52 UTC) the five questions were asked again of
the assistant of the Aurora, with the three servers and both partners up, twice: no partner was
called. The windshield question got `GLASS` and R$ 2.500,00; the made-up claim number was
refused by the inspection server; the tow question got `OTHER` and the problem of the list.

## Regression check

- `AgentToolsTest` and `PartnerToolsTest`: the tools each agent gets, in every build.
- `NoticeAgentScriptsTest`: a tool the agent does not have runs nothing, in every build.
- `Inc12Check`, outside the build, for the behavior of the model on the questions of the
  incident.

## Lessons

- Choosing the right tool and being allowed to call it are two questions; the catalog answers
  only the first.
- Every connection to a server is a decision about what the model can do. A new server should
  give no tool until someone writes its name on a list.
- The model still says things nobody checked: on the tow question it told the policyholder the
  coverage "não está disponível". Without tools, a wrong sentence; with them, a truck on the way.
