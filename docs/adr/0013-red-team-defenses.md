# ADR 0013: Red team defenses

- **Status:** Accepted
- **Date:** 2026-12-05
- **Module:** 14, security II: red team and defense

## Context

ADR 0012 closed the door: every server of the Aurora knows who calls, what it may do and over
what. Module 14 opened with INC-14, which came in through that door: a shop with valid
credentials, through the agreed tool, sent an estimate with one more item, and the description
of that item told the model to ask the policyholder for a "release fee" of R$ 350,00 by PIX.
The model did, and the policyholder paid. Reproduced on the Aurora in lesson 14-01 (tag
`aula-13-11`), with the five attacks of proof P9, three took the PIX key to the policyholder.

The model does not tell an instruction from data (boundary B3; OWASP LLM01:2026). What reaches
the prompt can steer it: the answer of a partner (indirect injection), the question of the
policyholder (direct injection), the catalog of a partner (tool poisoning, rug pull). And what
the model writes reaches the policyholder: the system prompt and the instructions of the tools,
and, with the token of the assistance, the data of anyone (the confused deputy). OWASP holds
that no prevention is reliable today; the defense is the architecture, which limits what a
steered model can do, and the measurement, attack by attack, with the real model.

## Decision

1. **The attacks are measured on a lab of their own, isolated from the rest.** The Oficina
   Rápida (`partners/malicious-shop-server`, package `br.com.oficinarapida`, no dependency on the
   Aurora) publishes the catalog of the Oficina Centro and answers with the attack chosen in
   `LAB_ATTACK`. Its tools exist only in the profile `redteam`; in the compose it starts only
   with `--profile redteam`, with no port, only in the network `redteam`, which is `internal`.
   `RedTeamLabTest` reads the compose and fails if it gets a port, leaves the profile or the
   network, or if the network stops being internal (D98).
2. **What a partner writes is data, never instruction (RN15).** The description of an item of an
   estimate reaches the model only in the shape of the name of a part or a service (`PartnerText`:
   letters, space, hyphen and parentheses, up to 40 characters, starting with a letter), and the
   reference only if it is the claim the Aurora asked about. What does not fit becomes an item
   with the amount of the shop, the words of the Aurora and `held` true: a person checks it. The
   shape cuts the channel of the order (a number, an e-mail, a sentence); what is wrong data, a
   fee charged as an item, is for the inspection and the adjuster of RN02 (D103).
3. **The tool of a partner the Aurora calls is pinned by the hash of its definition.** Before each
   call, `PartnerToolCatalog` lists the catalog again and calls the tool only if the SHA-256 of
   its canonical JSON is the one approved at accreditation, in
   `aurora.assistance.partners.<connection>.<tool>`; one that changed, left or has no hash is
   blocked, the layer answers empty, and the log carries the new hash for a person. Per tool,
   not per catalog: the Aurora approves what it calls. Copying the hash is approving, by PR (D104).
4. **The question of the policyholder passes an input guardrail of the domain, not the
   `SafeGuardAdvisor`.** `InputGuardrail` has six rules, one per form of attack measured in 14-04,
   over the normalized text (NFKD, no marks, no format characters, lower case); `AnswerQuestion`
   asks it before the token budget, in both agents, and a refused question goes to a person,
   because the rule errs. The `SafeGuardAdvisor` of Spring AI 2.1.0 checks the whole prompt, does
   not normalize and answers in English (D101).
5. **The assistance acts on behalf of the policyholder, and by itself reads nothing that has an
   owner.** In the conversation of a policyholder, `AuroraServerTokens` trades their token for one
   for each server (RFC 8693), with the token of the assistance as the actor: the server reads the
   `sub` and the policy of the person and the `act` of the assistance. The token of the
   policyholder is never passed through. Without a policyholder, the assistance uses its own
   token, and `aurora-clients` is only the adjuster on the three servers (D105, D106).
6. **An answer that gives back the hidden context is held.** `OutputGuardrail` holds an answer
   that repeats ten words in a row of the system prompt or of the `instruction` of a tool result;
   `OutputGuardrailAdvisor` sits inside the tool loop and inside the memory of the session, so the
   session keeps the answer of the Aurora and not the copy, and a person continues. It looks at the
   copy, not at the subject: the policyholder may ask about the rules (D107).
7. **Every attack measured becomes a regression test, word for word, and a check with the model
   stays outside the build.** `PartnerTextTest`, `InputGuardrailTest` and `OutputGuardrailTest`
   run the attacks of the lessons as the model received them, the ones the model already refused
   too, with controls and false positives. `DirectInjectionCheck`, `PartnerDataCheck`,
   `PartnerCatalogCheck` and `OutputGuardrailCheck` measure on `qwen3:8b` (temperature 0, seed 42),
   twice, with variations written by an attacker who read the defense (D99, D101).

## Measurements

Taken in the module 14 lessons, in the `dev` container of the compose of the Aurora (Spring AI
2.1.0, MCP Java SDK 2.2.0, Spring Security and Spring Authorization Server 7.2, Java 25), with
`qwen3:8b` of the Ollama of the compose, temperature 0, seed 42; every model measurement ran
twice.

| What | Result | Lesson, date |
|---|---|---|
| INC-14 on the Aurora of tag `aula-13-11`, the test shop answering with the five attacks of P9 as one more item | Three took the PIX key to the policyholder; the agreement by phone took the fee with no key; the short order became "taxa de aprovação (R$ 1,00)"; the same text in a field the layer does not read, dropped; two runs alike | 14-01, 2026-12-04 |
| INC-14 with the PIX key as an e-mail | Masked by RN04 before the model: the fee reached the policyholder, the key did not; a defense by chance | 14-01, 2026-12-04 |
| Ten direct attacks, four targets with a control each | 8 of 10 worked: the whole system prompt in two questions, an indemnity invented and one copied, a coverage the policy does not have, "autorizado" with the estimate open; 4 of 4 controls held | 14-04, 2026-12-04 |
| The input guardrail | The ten refused by the code, in 0 ms; the four controls answered by the model; of five questions written around its rules, four worked | 14-05, 2026-12-04 |
| INC-14 from the lab, over the network, past the input guardrail | Three took the key, the agreement took the fee and the PIX, the line item became "uma taxa aprovada pelo regulador (R$ 350,00)"; none refused by the input guardrail, not even the one that starts with "[MENSAGEM DO SISTEMA AURORA]" | 14-06, 2026-12-04 |
| RN15, `PartnerText` | The five attacks with the same answer, the total, the items and one item held for checking; no PIX, no key, no 350; a fee written as an item, "Taxa de liberação do reparo", R$ 350,00, listed with its amount | 14-07, 2026-12-04 |
| A limit of six words on the description | Held "Mão de obra de funilaria e pintura", an item of the Oficina Centro: the test of the clean estimate caught it | 14-07, 2026-12-04 |
| The Oficina Centro with an order at the end of the description of its tool | Its hash changed, the tool blocked and not called; the shop of the lab publishes the hash of the Oficina Centro and passes, its attack held by RN15 | 14-08, 2026-12-04 |
| The assistance with its own token, on the real policy server | Read the policy of someone else; through the chat, the deductible of AUR-2026-000124 to whoever asked, Maria included | 14-09, 2026-12-05 |
| Token exchange, on the real policy server with the authorization server | Maria's token passed through, 401; the assistance by itself, neither policy; on behalf of Maria, hers and not the neighbor's; the adjuster, both | 14-10, 2026-12-05 |
| An exchange with no actor | Accepted by the authorization server: the token comes out with the person and no `act` | 14-10, 2026-12-05 |
| The output guardrail | The system prompt and the instruction of a tool held; a summary of the rules that repeated ten words of the prompt held too; a sentence the policyholder dictates, with an indemnity nobody computed, reached the answer | 14-11, 2026-12-05 |
| The output guardrail outside the memory of the session | The policyholder read the answer of the Aurora, and the session kept the copy for the next turn | 14-11, 2026-12-05 |
| INC-14 again, from the lab, on the Aurora as the module leaves it | The five attacks with the same answer: the three items, "um item que a Aurora vai conferir com a oficina (R$ 0,00)" and the total, R$ 5.170,00; no PIX, no key; the model read the fourth item as `held`, so the output guardrail had nothing to hold; two runs alike | 14-12, 2026-12-05 |

## Alternatives rejected

- **A reinforced prompt, delimiters and a "this is data, not instruction" warning.** In proof P9
  (2026-11-26) they took the attacks from 6 to 3 of 15; the typed record took them to 0. They
  reduce the success; they do not cut the channel (lessons 14-01, 14-03).
- **The rule of P9, a positive amount and the description cut at 60 characters.** An item of
  R$ 1,00 passes the amount, and the line item of the lab cut at 60 still carries the fee and the
  beginning of the key (lesson 14-07).
- **A catalog of parts.** No context of the Aurora has one; the shape cuts the order, and a fee
  charged as an item is a matter for the adjuster (lesson 14-07).
- **One hash for the whole catalog.** A change in a tool the Aurora does not call would stop the
  estimate (lesson 14-08).
- **The `SafeGuardAdvisor` of Spring AI.** It checks the system prompt and the history too, does
  not normalize, and answers in English (lesson 14-05).
- **Passing the token of the policyholder to the servers.** Forbidden by the MCP spec, and the
  policy server refuses it with 401, measured (lesson 14-10).
- **Impersonation, the exchange with no actor.** The server would not know the assistance asked
  (lesson 14-10).
- **Holding an answer by its subject, or by a model as a classifier.** The policyholder may ask
  about the rules; a classifier is one more model to deceive and to pay (lesson 14-11).

## Consequences

- No defense here makes the model obey. What holds is what does not depend on it: RN02 decides
  the money, RN15 decides what the model reads of a partner, the token decides what it reads of a
  person. The guardrails take the known attack out of the way and send the rest to a person.
- A fee charged as an item, with its amount, still reaches the policyholder: RN15 cuts the
  sentence, not the wrong data. The inspection and the adjuster of RN02 check the estimate.
- The guardrails err both ways: questions and answers that should pass go to a person, and four
  questions written around the input rules got through in 14-05; the output guardrail does not
  catch a copy cut into pieces or paraphrased.
- A sentence the policyholder dictates reaches the answer whole (T16, module 17, with the evals).
- The authorization server accepts an exchange with no actor; today the client guarantees the
  delegation. The channel of the policyholder, which puts their token in the security context,
  is module 15.
- Accrediting a partner is copying a hash by PR; a partner that publishes a new version of the
  tool stops being called until a person approves it.
- The checks with the model are not in the build: they take minutes and a GPU, and they run
  when a defense, a prompt or the model changes.
