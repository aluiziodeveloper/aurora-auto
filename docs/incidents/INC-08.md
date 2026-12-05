# INC-08: The policy that covered nothing

- **Date:** 2026-11-30
- **Module:** 08, Tool calling and tool design
- **Status:** Resolved; the questions of the incident answered right, twice, at the end of the
  module
- **Reproduction:** lesson 08-01, a probe outside the repository on the Ollama of the compose; after
  the fix, `Inc08Check` (lesson 08-12)

## Summary

The first tools of the assistant were the ones of the bench of lesson 01-08: `checkCoverage`
answered `{"covered": true}` or `{"covered": false}`, and the coverage was a text with the
accepted values in its description. A policyholder whose policy has collision asked which
coverages it had. The assistant answered that the policy had no coverage at all.

## Impact

Reproduced on 2026-11-30 with `qwen3:8b`, temperature 0, seed 42, the policy `AUR-2026-000123`
with collision only, twice, with the same calls and the same outcome:

- The coverage as text, the open question: one call, with the whole list of the description,
  "COLLISION, THEFT, FIRE, GLASS ou THIRD_PARTY", as the coverage; `{"covered": false}`; "não
  possui nenhuma cobertura ativa".
- The coverage as an `enum`, the obvious fix: five calls, all right, in one request, 49.9 s;
  `COLLISION` true and the others false; "não possui cobertura para colisão, roubo, incêndio,
  vidro e terceiros".
- The windshield, as text: one call, `GLASS`, and the right answer.

The title of the plan, a tool called forty times, did not reproduce: in nine attempts, no loop
went past five calls (D48).

## Cause

- **The tool was the shape of the data, not of the question.** "Which coverages" has no tool:
  the model made one out of five calls, or out of one wrong argument.
- **The result did not say what it was about.** Five booleans in a row, with no coverage named,
  and the model matched them wrong.
- **The argument had no schema.** A list in a description reads as a value.
- **No test asked the model an open question.** The bench of lesson 01-08 checked that the model
  calls tools, not what the policyholder reads after.

## Fix

- A tool per question of the policyholder: `checkCoverage` and `listCoverages`, each through a
  use case of the assistant, with a result that names the policy, the coverage and the status
  (lessons 08-03 to 08-05).
- The coverage as an `enum` with `OTHER`, descriptions in Portuguese that say when to use each
  tool and what each status means, and errors as problems in Portuguese (lessons 08-05, 08-06).
- A limit of calls per turn and a budget of tokens per conversation (lesson 08-07).

The questions of the incident, asked again at the end of the module (2026-12-02), through the
whole assistant, with every tool of today, in a new conversation each. The same calls and
answers in two runs:

```
> Quais coberturas a minha apólice AUR-2026-000123 tem?
    the model calls listCoverages {"policyNumber":"AUR-2026-000123"}
A apólice AUR-2026-000123 está vigente e possui a cobertura de colisão com franquia de R$ 2.500,00.
> Bati o para-brisa numa pedra na estrada. A minha apólice AUR-2026-000123 cobre a troca de vidros?
    the model calls checkCoverage {"coverage":"GLASS","policyNumber":"AUR-2026-000123"}
A apólice AUR-2026-000123 não cobre a troca de vidros.
> Bati na traseira de outro carro. A minha apólice AUR-2026-000123 paga o conserto do carro dele?
    the model calls checkCoverage {"coverage":"THIRD_PARTY","policyNumber":"AUR-2026-000123"}
A sua apólice AUR-2026-000123 não cobre danos a terceiros.
```

One call per question, about 22 s each. The third party, which went with no call in lessons 08-06
and 08-07, had the right call here, in both runs.

## Regression check

- `CoverageToolTest`: the result of the policy reaches the model naming the coverage, and the
  descriptions of the tools of the policy say what each status means and offer no number to copy.
- `CoverageToolsTest`, `ToolProblemsTest` and `ToolCallLimitsTest`: the problems in Portuguese,
  the limit of calls, and what the next turn reads.
- Outside the build, `ToolDescriptionsCheck` and `Inc08Check`: the questions on the model, before
  a description, a prompt or a model changes.

## Lessons

- A tool answers a question of the policyholder, and its result says what it answers; the model
  does not join the pieces.
- The model reads everything that reaches it, and believes it: the descriptions, the examples,
  the messages of the framework. What the Aurora does not write for it, it should not read.
- A verdict on the model depends on the context it ran in. Each check says what it measured, with
  which prompt and which tools.
