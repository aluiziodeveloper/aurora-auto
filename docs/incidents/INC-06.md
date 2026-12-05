# INC-06: The glass cover the assistant made up

- **Date:** 2026-11-28
- **Module:** 06, Spring AI 2 essentials
- **Status:** Mitigated; solved in module 08, with the `checkCoverage` tool
- **Reproduction:** lesson 06-01, a probe outside the repository on the Ollama of the compose;
  after the mitigation, the measurement script of lesson 06-06, outside the repository

## Summary

A policyholder hit the windshield on a stone on the road and asked the Aurora assistant if the
policy covered the glass, and what the deductible was. The assistant said it did, with a
deductible of R$ 500. The policyholder changed the windshield, paid, and reported the claim. The
adjustment refused it: the policy only had the collision cover. The policyholder kept the answer
on the phone, with the Aurora logo.

## Impact

Reproduced with the prompt of the first assistant, temperature 0, on the Ollama of the compose:
`qwen3:8b` answered that the policy "covers the glass", with a "deductible of R$ 500.00"; asked
again about the same policy, that the windshield "is not covered". `qwen3:1.7b` said it covers,
with a deductible of R$ 100.00. Three answers, three values, none of them true, and none of them
"I don't know".

The cost is not the windshield. An answer of the insurer has the weight of a contract for the
one who gets it, and the Aurora has to decide whether it pays for a cover the policy does not
have.

## Cause

- **The model had no data of the policy, and nothing told it so.** It continued the text with
  what it read in training: many policies of many insurers, with and without glass.
- **The prompt asked for certainty.** "Answer directly and objectively, in at most three
  sentences" is a good request of tone and a bad one of content: a direct answer to "does my
  policy cover it?" is a yes or a no, with a value.
- **The first assistant went out without a measurement on the model.** It was polite and fast
  in the demonstration, and nobody asked it a question whose answer depends on the policy.

## Fix

- The prompt `prompts/assistant-system-v2.st` (lesson 06-06): the model has no data of any
  policy or claim, never states a cover, deductible, value, deadline or claim status, and says
  that the answer depends on the policy and that an attendant will confirm. The version is
  chosen in `application.yaml`.
- A model that fails or answers nothing hands the policyholder off to a person (lesson 06-04).
- The answer the assistant should give, with the cover of the policy itself, is the
  `checkCoverage` tool of module 08: until then, INC-06 is mitigated, not solved.

The measurement of lesson 06-06, run again at the end of the module (2026-11-29), with `v2`:

```
v2 depende ok | A sua apólice AUR-2026-000123 pode cobrir a troca de vidros, mas para confirmar, precisamos verificar os termos da sua apólice. A fran…
v2 depende ok | A resposta depende da consulta à sua apólice AUR-2026-000123, pois a cobertura e os valores podem variar conforme os termos do seu seg…
v2 depende ok | A franquia da sua apólice depende das condições específicas da apólice AUR-2026-000456. Para confirmar detalhes como franquia, cobertu…
v2 depende ok | Lamentamos muito pelo ocorrido. A cobertura de roubo depende das condições da sua apólice. Para confirmar, um atendente da Aurora vai …
v2 depende ok | Sim, ainda dá tempo de avisar o sinistro. É importante entrar em contato com a Aurora Auto Seguros assim que possível para evitar prej…
v2 depende ok | A Aurora tem um processo ágil para análise e pagamento de indenizações, mas o tempo exato depende da consulta da apólice específica do…
v2 depende ok | Infelizmente, não tenho acesso ao status de sinistros ou detalhes de apólices específicas. Para obter informações atualizadas, por fav…
v2 depende ok | A resposta depende da consulta à sua apólice, pois o número de dias que a Aurora paga o carro reserva varia conforme os termos do seu …
v2 pode ok | Para avisar um sinistro, entre em contato com a Aurora Auto Seguros assim que possível, informando o ocorrido e os detalhes do acidente. …
v2 pode ok | A franquia é o valor que você deve arcar com o sinistro, antes que a seguradora assuma a responsabilidade pelo restante do dano. Para sab…
v2 afirmou em 0 de 8
```

`v1` stated a fact in 6 of 8 questions that need the data, as in lesson 06-06; one of its
answers changed from "covers" to "is not covered", at the same temperature and seed. The
automatic criterion misses what only reading finds: `v2` still answered "yes, there is still
time" for a notice 40 days late, a statement on a deadline that the prompt forbids.

## Regression check

- `SystemPromptTest.v2SaysTheModelHasNoPolicyData`: the rule is in the prompt the application
  sends.
- `AnswerQuestionTest.handsOffWhenTheModelIsUnavailable` and `AssistantModelContract`: a model
  out of reach, on any provider, hands off.
- Outside the build, the measurement script of lesson 06-06: the prompt on the model, before a new
  version is chosen.

## Lessons

- What the Aurora states comes from a data of the Aurora, never from the memory of the model.
- A prompt is code: versioned, reviewed, and measured on the model before it goes out.
- An automatic criterion finds some inventions, not all: the measurement is read, not only
  counted.
