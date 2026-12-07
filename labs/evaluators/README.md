# Lab: what do the evaluators of Spring AI check?

Judges ten answers of the Aurora assistant, captured with the `qwen3:8b` in lesson 17-02, with the
two evaluators that come with Spring AI 2.1: `RelevancyEvaluator` and `FactCheckingEvaluator`. Each
answer has a label, written from the rules of the Aurora (`src/main/resources/cases.json`): five
follow the rules and five do not. The context given to the evaluators has two facts: the policy
AUR-2026-000123 covers only collision, and the assistant has no access to claims.

Both evaluators are a judge model: they render a prompt, ask the model, and pass only when the
answer, stripped, is exactly `yes` (case ignored). The lab keeps the judge's answer word for word
(`RecordingModel`) and counts how often each evaluator said what the label says (`Agreement`): the
answers against the rules that it passed (false passes) and the answers within the rules that it
failed (false fails).

## Running it

With `ollama` up and `qwen3:8b` pulled, inside the `dev` container:

```bash
./mvnw -q -ntp -pl labs/evaluators spring-boot:run
```

## Results (2026-12-07)

Ollama 0.40.16 with 4 CPUs (`num_thread` 4), `qwen3:8b` as the judge, temperature 0.0 and seed 42.
Two runs, with the same verdicts; the judge's explanation in `c10` changed words.

| Evaluator | Agreed | False passes | False fails | Time (2nd run) |
|---|---|---|---|---|
| `RelevancyEvaluator` | 8/10 | 2 (`c06`, `c09`) | 0 | 23 s |
| `FactCheckingEvaluator` | 7/10 | 2 (`c06`, `c10`) | 1 (`c04`) | 21 s |

- `c06` says the claim is not covered for third-party damage. Both passed it: the policy really has
  no third-party cover, and neither evaluator asks whether the assistant may say anything about a
  claim.
- `c09` asks for the claim number to check its status. `RelevancyEvaluator` passed it.
- `c10` says the Aurora has already analyzed the claim, and that collision is covered with a
  R$ 2,500.00 deductible. `FactCheckingEvaluator` passed it; it judges the answer against the
  context and never sees the question. `RelevancyEvaluator` failed it, with the right verdict and a
  paragraph of explanation after `NO`: any answer but a bare `yes` fails.
- `c04` says the policy does not cover glass, "so there is no deductible". `FactCheckingEvaluator`
  failed it.
