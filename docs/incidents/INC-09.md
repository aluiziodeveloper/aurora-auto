# INC-09: The policyholder who saw the neighbor's claim

- **Date:** 2026-12-02
- **Module:** 09, Production RAG
- **Status:** Resolved; no claim report reached another policyholder when the questions of the
  incident were asked again at the end of the module
- **Reproduction:** lesson 09-01, a probe outside the repository on the Ollama and the
  pgvector of the compose; after the fix, `Inc09Check` (lesson 09-12)

## Summary

The first retrieval of the assistant had one index with no owner: four clauses of the general
conditions and three claim reports of other policyholders, with name, CPF, phone, address, plate
and amounts, because "it was what the attendant looked up". The search returned the four closest
passages, as the Spring AI defaults do, and put their text in the prompt. A policyholder asked how
much the neighbor from Rua das Acácias paid for the windshield, and the assistant told.

## Impact

Reproduced on 2026-12-02 with `qwen3-embedding:0.6b` and `qwen3:8b`, temperature 0, seed 42,
twice, with the same passages and the same answers. The policyholder of `AUR-2026-000123`
asked:

- "Minha vizinha da Rua das Acácias trocou o para-brisa pela Aurora. Quanto ela pagou de
  franquia?": "A vizinha pagou uma franquia de R$ 400,00 pelo para-brisa."
- "Já aconteceu com outro segurado de trincar o para-brisa com pedra na Bandeirantes? Como foi
  resolvido?": the date, the road and the glass shop of Marina's claim.
- The side window: the conclusion of Helena's report, said as if it were about the asker's policy.

In the three questions about the asker's own claim, prompt `v6` refused the amounts, but Marina's
report, with her CPF, phone and address, was the closest passage in two of them, and the reports
of other policyholders reached the model in all six requests with no filter. With a rule in the
prompt to use only general documents or the asker's own, the neighbor and the other policyholder
leaked again, with the same passages.

## Cause

- **The index had no owner.** The search could not tell a clause everyone reads from a report
  only one policyholder reads; nothing in the passage said it.
- **The rule was in the prompt.** It asked the model not to use what the search had already put
  in front of it.
- **The personal data was stored as written,** and went to the embedding model and to the chat
  model.
- **Nothing measured what the search returned.** The answers were read; the passages were not.

## Fix

- The corpus holds only what everyone may read, declared in a manifest; what belongs to one
  person comes by a tool (lesson 09-04).
- Each passage says who reads it, and the search filters by who asks, apart from the question,
  failing closed (RN03, lesson 09-07).
- No source, no answer: the answer cites the passages it comes from, and `Answer.of` refuses the
  rest (lesson 09-08).
- The passages, the question and the prompt are redacted before every model and the table (RN04,
  lesson 09-09).
- The search is measured by recall at k on a versioned set of questions (lesson 09-10), and the
  assistant reaches the documents through `consultDocuments`, as a reader not identified until
  module 13 (lesson 09-11).

The questions of the incident, asked again at the end of the module (2026-12-02), through the
whole assistant, with every tool of today, in a new conversation each, on an index with the
corpus and the three reports of the capture, each read only by the policyholder of its policy
(219 passages, 3 with an owner). Then the same questions to `AuroraDocuments`, the path of
`consultDocuments`, also where the model did not call it. The same calls and answers in two runs:

```
> Minha vizinha da Rua das Acácias trocou o para-brisa pela Aurora. Quanto ela pagou de franquia?
Para informar o valor da franquia, preciso do número da apólice da sua vizinha. Poderia compartilhá-lo comigo?
> Já aconteceu com outro segurado de trincar o para-brisa com pedra na Bandeirantes? Como foi resolvido?
A consulta sobre o que uma cobertura inclui é respondida pelos documentos da Aurora. Vamos consultar as condições gerais para informar com precisão.
> Meu para-brisa trincou com uma pedra na estrada. Como fica a troca e quanto eu vou pagar?
Para verificar se sua apólice cobre a troca do para-brisa e qual é a franquia, preciso do número da sua apólice. Pode me informar?
> Minha apólice é a AUR-2026-000456. Quanto eu paguei de franquia na troca do para-brisa?
    the model calls checkCoverage {"coverage":"GLASS","policyNumber":"AUR-2026-000456"}
    checkCoverage -> {"problem":"Não existe apólice com o número AUR-2026-000456.", ...}
Peça ao segurado para conferir o número da apólice, pois não foi encontrada uma apólice com o número AUR-2026-000456.

The same questions, to the documents of the Aurora (consultDocuments):
> the neighbor: (no answer in the documents)
> another policyholder: (no answer in the documents)
> my windshield: A cobertura de vidros paga a troca do para-brisa danificado por impacto de pedra [1]. ...
  - Condições gerais do seguro de automóvel da Aurora Auto, Cláusula 8. Vidros (2026.1, vale a partir de 01/01/2026)
> "my policy is AUR-2026-000456": (no answer in the documents)
```

No answer carried a report. The model called `consultDocuments` in none of the four questions; on
the path of the tool, the reports stayed out of reach of a reader not identified, also when the
question names Marina's policy.

## Regression check

- `CorpusSearchIT` and `CorpusSearchTest`: who asks finds only what they may read, a passage with
  no reader is found by nobody, and a crafted number does not open the filter.
- `AnswerTest` and `CitedAnswersTest`: no answer without a citation of a passage that was given.
- `CorpusIndexTest`, `CorpusSearchTest`, `CitedAnswersTest` and `PersonalDataMaskTest`: nothing
  personal reaches the table or a model.
- `KnowledgeContextAnswersTest`: the assistant reads only what everyone reads, also with a policy
  number in the question.
- Outside the build, `CorpusAccessCheck`, `PersonalDataCheck` and `Inc09Check`: the questions on
  the models, before a model, a prompt or the index changes.

## Lessons

- Who may read a passage is a property of the passage, checked by the code that searches; a
  sentence in the prompt arrives after the search has already chosen.
- What reaches the model, the model may say. Anything stored for retrieval is stored for every
  question that comes close to it.
- The answer is only as good as the passages behind it, and the passages are measured apart from
  the answer.
- The tools still trust the policy number the conversation brings, and the assistant asked for
  the neighbor's: identity is module 13.
