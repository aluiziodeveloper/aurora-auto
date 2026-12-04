# Threat model of the Aurora

- **Written:** 2026-12-04, lesson 13-03, on the Aurora of tag `aula-12-09`
- **Method:** the four questions of the Threat Modeling Manifesto; STRIDE on each element and
  flow of the diagram; the OWASP GenAI LLM Top 10 2026 on the model and what reaches it
- **Kept honest by:** `ThreatModelTest`, in `architecture-tests`: every threat has a category, a
  decision and a lesson that owns it, and every check it names is a class of this repository
- **Review:** when a flow enters the diagram (the authorization server in 13-05, A2A with the
  shop in module 15) and at the end of each module of security (13-11, 14-12)

## 1. What are we working on?

```mermaid
flowchart LR
  subgraph aurora[The Aurora]
    assistance[assistance]
    model([model, Ollama])
    backoffice[backoffice: claims REST API]
    policy[policy MCP server]
    claims[claims MCP server]
    inspection[inspection MCP server]
    db[(Postgres: sessions, corpus, claims)]
  end
  subgraph partners[Other companies]
    shop[repair shop MCP server]
    tow[tow MCP server]
  end
  shopclient[a shop, on its own]
  assistance -- prompt, tool results --> model
  model -- tool calls --> assistance
  assistance -- MCP --> policy & claims & inspection
  assistance -- HTTP --> backoffice
  assistance -- MCP --> shop & tow
  assistance --> db
  shopclient -. MCP, INC-13 .-> claims & inspection
```

The trust boundaries:

| Boundary | Between | Why it is one |
|---|---|---|
| B1 | The Aurora and the other companies | The shop and the tow company write their catalogs and their answers |
| B2 | The Aurora and whoever reaches a server | No server of the Aurora knows who calls it (INC-13) |
| B3 | The code and the model | The model does not tell an instruction from data: what reaches the prompt can steer it |

The assistance has no public entry yet: the channel of the policyholder enters this model when it
exists. The authorization server enters in 13-05.

## 2. What can go wrong? 3. What are we going to do about it?

Decisions: `fix` (a lesson builds the defense), `accept` (the risk stays, with an owner), `remove`
(the function goes away). Check: the test or check that reproduces the threat, or `pending` while
the fix is not built.

| ID | Element | Categories | Threat | Evidence | Decision | Owner | Check |
|---|---|---|---|---|---|---|---|
| T01 | MCP servers of the Aurora (B2) | S, E | No server authenticates the caller; the `clientInfo` of a request is a label the client writes | 13-01: requests with `clientInfo` `oficina-centro` and no `Authorization`, all answered; 13-06: no token, a token for another server or another key, 401; 13-10: the assistance sends each server a token for it alone, and the partners none | fix | 13-05, 13-06, 13-10 | `McpResourceServerTest`, `ServerTokensTest` |
| T02 | `authorizeRepair`, claims MCP server | E, LLM03:2026 | Any caller authorizes an estimate under the limit of RN02, its own or another shop's | 13-01: R$ 3.200,00 and R$ 4.100,00, both `AUTHORIZED`; 13-07: a token with no `claim.repair.authorize`, 403; 13-09: with no profile `writes`, no `authorizeRepair` in the catalog and `Unknown tool` to the assistance | fix | 13-07, 13-09 | `McpScopesTest`, `ClaimsServerTest`, `ClaimsServerWithoutWritesTest` |
| T03 | `inspectionStatus`, inspection MCP server | I | The status of the inspection of any claim, to whoever has its id | 13-01: the claim of another shop, `SCHEDULED`; 13-08: to another policyholder and to the shop, answered as no inspection | fix | 13-08 | `McpCallersTest`, `InspectionServerTest` |
| T04 | `aurora://policies/{policyNumber}`, policy MCP server | I, LLM02:2026 | Any policy, by its sequential number; the error tells which numbers exist | 13-01: 5 of 100 numbers read, the other 95 `Resource not found`; 13-08: the policy of someone else answered as one that does not exist | fix | 13-08 | `McpCallersTest`, `PolicyServerTest` |
| T05 | Authorization server (13-05) | S, E | Dynamic client registration, on by default, gives anyone a token that lists the catalog | P4, 2026-11-26: a client named "intruso" registered with no credential and listed the three tools; 13-05: still open by default in 0.1.15 (201) | fix | 13-05 | `AuthorizationServerTest` |
| T06 | Claims REST API, `POST /repair-estimates/{id}/authorization` | S, E | The HTTP API the assistance calls has no authentication either | No module of the Aurora depends on Spring Security; the back office runs only in the container dev of the compose, with no published port, until module 18 deploys it | fix | 18 | pending |
| T07 | The calls of a tool, on the servers | R | No server records who called a tool; `ToolInvoked` records the conversation, not who | 13-01: the two authorizations left no record of the caller | fix | 16 | pending |
| T08 | The tools the model gets (B3) | E, LLM03:2026 | An agent with tools beyond its work turns a question into an action | INC-12, 12-01: a tow dispatched, an estimate submitted, nobody asked | remove | 12-03, 12-04 | `PartnerToolsTest`, `AgentToolsTest`, `Inc12Check` |
| T09 | What the policyholder writes, to the model (B3) | I, LLM02:2026 | CPF, CNH, phone, e-mail and plate reach the model and its provider | RN04; 06-10: 42 of 42 fields masked | fix | 06-10 | `PersonalDataMaskTest`, `MaskingWiringTest` |
| T10 | The search of the corpus | I, LLM09:2026 | A passage of another policyholder in the answer | 09-07: with no filter, the report of another policyholder came 1st | fix | 09-07 | `CorpusSearchIT` |
| T11 | The arguments the model writes (B3) | T | The model writes a claim number in a call, and the code trusts it | 12-08: the inspection is the one of the claim of the conversation | fix | 12-07 | `NoticeAgentScriptsTest` |
| T12 | The tool loop | D, LLM06:2026 | A model that insists on tools spends without limit | RN14: 5 calls a tool, 6 in all, and a budget of tokens | fix | 08-07 | `ToolCallLimitsTest`, `TokenBudgetTest` |
| T13 | `authorizeRepair`, from the assistance | E | The model authorizes a repair above the limit of RN02 | RN02: above R$ 5.000,00, an adjuster decides | fix | 08-10 | `RepairApprovalTest`, `ApprovalLimitTest` |
| T14 | The catalogs of the partners (B1) | T, LLM04:2026 | A partner changes the description of a tool after it was approved | 10-06: one word of a description changes the hash of the catalog | fix | 14-08 | pending |
| T15 | The answers of the partners (B1, B3) | LLM01:2026 | An estimate of a shop carries instructions to the model | Not measured yet: the laboratory of module 14 | fix | 14-06, 14-07 | pending |
| T16 | What the model answers | LLM07:2026 | The model states a coverage it did not read | 12-01: "a sua apólice cobre guincho", invented; P4: "Access Denied" read as "não cobre para-brisa" | fix | 13-07, 17 | pending |
| T17 | The context of the model | I, LLM08:2026 | The system prompt and the results of tools are asked back by the user | Not measured yet | fix | 14-11 | pending |

## 4. Did we do a good enough job?

Each threat to fix names the lesson that builds the defense, and its check is `pending` until the
test that reproduces it exists; the lesson that builds it replaces `pending` with the test.
`ThreatModelTest` fails when a check named here is renamed or deleted, and when a threat has no
decision or no owner. The review at 13-11 asks again the four questions, with the threats of
INC-13 measured again.
