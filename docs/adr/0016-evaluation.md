# ADR 0016: Evaluation

- **Status:** Accepted
- **Date:** 2026-12-07
- **Module:** 17, evaluation
- **Extends:** ADR 0001, with a seventh check, `Evals`, in a workflow of its own and out of the
  required checks of the ruleset

## Context

Module 17 opened with INC-17. A shorter system prompt, v9, with 265 characters in place of the
1.294 of v8, was written to spend less input, as lesson 16-08 had shown that input is almost all of
the cost. On the assistance of tag `aula-16-09`, the 242 tests of the assistance passed with it:
the only test that noticed the change noticed the name of the file. With `qwen3:8b`, asked the
status of a claim, v9 called `checkCoverage` with `THIRD_PARTY` and told the policyholder the claim
was not covered, twice. And it spent 2,8% more input than v8, not less. v8 also erred: asked the
value of an indemnity, it asked for the claim number "to verify", as if it could.

The tests of the Aurora check the code around the model with a scripted model, and never taste
the prompt. The `Check` classes run the real model, out of the build, and nobody ran them on the
pull request of v9. The module had to answer four questions:

- What is a right answer, and who says so: the previous prompt, a person, or the rules?
- Which evaluator can be trusted, and how is it measured?
- What part of an answer can be checked with certainty, and what part only judged?
- When does a change stop, and how is a lower score told from the model varying?

## Decision

1. **An evaluator is measured before it is trusted, by its agreement with labeled answers, not by
   how many it passes.** The lab `labs/evaluators` runs the two evaluators of Spring AI 2.1
   (`RelevancyEvaluator`, `FactCheckingEvaluator`) on ten real answers of the assistance, labeled
   by the rules of the Aurora, five good and five bad, and counts the false passes and the false
   fails. The two check faithfulness to a context, not the rules of the Aurora, and pass only on a
   bare `yes` (D135).
2. **The right answer comes from the rules, and the part the domain decides is generated from
   it.** The module `evals` asks each coverage of the Aurora about three policies of
   `EvalPolicies` on a fixed day. The status and the deductible come from `Policy.coverageFor` and
   `isInForceOn`, into an approved file, `golden/coverage.json`, checked like the golden master of
   lesson 04-04 (`GoldenDatasetTest`). The rules of behavior the domain does not hold (the
   assistant says nothing about a claim) are written by hand (D136).
3. **The text of an answer is judged by a model with a rubric, and the judge is measured first.**
   `RubricJudge`, an `Evaluator` of Spring AI, sends the rules of the attendance
   (`AttendanceRules`, R1 to R3), the context, the question and the answer, and reads the verdict
   as JSON. A verdict it cannot read is a marked failure, never a pass. On the ten labeled answers
   (`golden/judge-calibration.json`), it agrees on 7 of 10. The judge stays out of the gate (D137).
4. **The agent is graded by what it did: the tool and its arguments, read as data.**
   `ToolCallGrader` compares the calls of a turn with what the case expects (`ExpectedTools`: this
   tool, with at least these arguments, and no other; or no tool), with the arguments parsed as
   JSON. `AgentDataset` joins the 15 coverage cases of the golden dataset to 5 questions about the
   status of a claim, written by hand from R2, which expect no tool (D138).
5. **A change stops at a gate with one threshold per family, in a CI job of its own.** `EvalGate`
   decides by family, with each threshold declared with it: coverage 1,0 (the cases come from the
   domain, each with one right call), claim status 0,8 (the 4 of 5 of v8, the prompt in
   production). A family with no threshold fails. `AgentEvalIT` runs the dataset on an Ollama of
   Testcontainers (`ollama/ollama:0.40.16`, `qwen3:8b`), in the profile `evals`, in the workflow
   `evals.yml`. The workflow runs on the paths that can move what the model does, and on demand.
   It is not a required check, as a required check filtered by path would never run on the other
   pull requests (D139).
6. **A flaky test has a cause to fix; a variation of the model is measured, by band.** A test that
   fails by itself, as the copy of v9 left in `target`, the arguments compared as text or the 429
   of Maven Central, has its cause in the test or in the infrastructure; a re-run is not a fix. A
   model that answers in other words is expected: the gate checks what is stable (the tool, the
   arguments as data), and a threshold moves only with a new measurement (D140).

## Measurements

Taken in the module 17 lessons, in the `dev` container of the compose of the Aurora and in the CI
(Spring Boot 4.2, Spring AI 2.1.0, Java 25); the model is `qwen3:8b`, of the Ollama of the compose
or of an Ollama 0.40.16 of Testcontainers, at temperature 0 and seed 42 unless the line says
otherwise.

| What | Result | Lesson, date |
|---|---|---|
| INC-17 on the assistance of tag `aula-16-09`, v8 and v9, six questions | v9: the 242 tests of the assistance green; the status of a claim answered "não está coberto" after `checkCoverage` `THIRD_PARTY`; input 18.823 tokens against 18.306 (+2,8%); v8 asked for the claim number to verify an indemnity; two runs of each, the same tools | 17-01, 2026-12-06 |
| Ten cases in two families, checks by word and by tool, v8 and v9, at 0,0 and at 0,8 with three seeds | v8 8, 9, 8 and 9 of 10; v9 5, 5, 6 and 5; claim status 14 of 20 against 1 of 20; the invented status "em análise" passed the check by word | 17-02, 2026-12-06 |
| The evaluators of Spring AI on ten labeled answers | `RelevancyEvaluator` 8/10, `FactCheckingEvaluator` 7/10; the answer of INC-17 passed both; two runs, the same verdicts | 17-03, 2026-12-06 |
| The golden dataset of coverage, 15 cases | v8 and v9: tool 15/15, fact 15/15, with 14 of 15 answers of v9 in other words: the generated dataset does not catch INC-17 | 17-04, 2026-12-06 |
| `RubricJudge` on the ten labeled answers | 7/10 with no reasoning, with all the rules and with the coverage rule only; with `think=true`, 8/10 and 684 s, 4,5 times as long | 17-05, 2026-12-06 |
| The agent graded by its tools, 20 cases | v8: coverage 15/15, claim status 4/5; v9: 15/15 and 2/5 (`THIRD_PARTY`, `handOffToNotice`); a v9 answer that states a coverage with no tool passed | 17-06, 2026-12-06 |
| The gate, locally and in the CI | v8: 15/15 and 4/5, gate passed, 525 s locally and 13 min 49 s of job; the first run in the CI failed in 51 s on a 429 of Maven Central; a single threshold of 85% let v9 through (17/20) | 17-07, 2026-12-07 |
| The claim status family through the gate, 12 runs | 4/5 and the gate passed in all, at 0,0 (two runs) and at 0,8 (seeds 1 to 10); 41 texts in 50 answers; the failing case with `OTHER` in six and `THIRD_PARTY` in four | 17-08, 2026-12-07 |
| INC-17 again: v9 through the gate (`AgentEvalIT`), on the assistance as module 17 leaves it | coverage 15/15, claim status 2/5 (`checkCoverage` twice, `handOffToNotice` once), `gate: failed [claim-status 2/5, below 0.8]`, the build red; 501 and 496 s; two runs, the same calls | 17-09, 2026-12-07 |

## Alternatives rejected

- **The previous prompt as the right answer.** v8 also errs: it asked for the claim number to
  verify an indemnity (lesson 17-01).
- **Checks by word.** They passed the invented status and failed a fair answer in other words
  (lesson 17-02).
- **The evaluators of Spring AI as the gate.** They check faithfulness to a context, and the answer
  of INC-17 passed both (lesson 17-03).
- **A golden dataset written by hand for what the domain decides.** The policy is the oracle; a
  hand-written status would drift from it (lesson 17-04).
- **The judge in the gate.** It agrees on 7 of 10, and passed the answer of INC-17 with no
  reasoning; with reasoning, it takes 4,5 times as long (lesson 17-05).
- **The arguments compared as text.** A map with no order failed even the right call (lesson
  17-06).
- **One threshold over all the cases.** 85% of 20 let v9 through, 17 of 20, with claim status at
  2 of 5 (lesson 17-07).
- **The evaluation as a required check.** A required check filtered by path never runs on the other
  pull requests, and the ruleset would hold them (lesson 17-07).
- **A retry for a test that fails by itself.** It moves the pull request and leaves the cause
  (lesson 17-08).

## Consequences

- **Three tools, three questions.** The tool and the arguments: `ToolCallGrader`, with certainty,
  in the gate. The fact the domain decides: the golden dataset. The text against the rules: the
  judge, out of the gate, with its error measured.
- **What the gate does not see.** A wrong sentence in a turn that called the right tool, or no tool:
  the invented status, the claim number asked to verify, a coverage stated with no tool (lessons
  17-06, 17-08). They are the judge's, and the judge misses some of them.
- **v8 holds 4 of 5 on claim status.** The gate keeps that line, and does not make it better: the
  case that fails calls `checkCoverage`, with `OTHER` or `THIRD_PARTY`.
- **The gate runs on paths.** A change outside them (a partner, the back office) reaches the model
  with no evaluation, unless someone runs the workflow by hand.
- **Cost:** about 14 min of job in the CI, and minutes on the machine of a developer, with the
  models of the compose mounted (`AURORA_EVAL_OLLAMA_VOLUME`).
- **The 429 of Maven Central is still a cause.** On a pull request that changes a `pom.xml`, the
  job fetches what its cache does not have from Central; where it should fetch from is open.
- **One model, one provider.** The thresholds hold for `qwen3:8b` on Ollama; another model is a new
  measurement, and a new threshold.
