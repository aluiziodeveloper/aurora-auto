# INC-17: The new prompt that made it all worse

- **Date:** 2026-12-06
- **Module:** 17, evaluation
- **Status:** Resolved. A change to the prompt, to the code of the assistant or to its tools is
  evaluated on the real model before it reaches `main`, and stops below the threshold of a family
  (ADR 0016). The text of an answer stays out of the gate.
- **Reproduction:**
  - lesson 17-01: a probe outside the repository, on the assistance of tag `aula-16-09`, with the
    beans of the application, `qwen3:8b` and six questions, with v8 and with v9;
  - lesson 17-09: v9 through the gate of lesson 17-07 (`AgentEvalIT`), on the assistance of `main`
    after tag `aula-17-07`.

## Summary

Lesson 16-08 showed that almost all of the cost of a conversation is input, and that the system
prompt goes with every call to the model. Someone on the team read it and made the prompt shorter:
v8 had 1.294 characters, with rules about the policy, the documents, the claims and the errors of
the tools; v9 had 265, who the assistant is, the tone, and one sentence to use the tools. The pull
request changed one line of `application.yaml`, and passed.

Days later, the ombudsman heard from a policyholder who had asked the status of a claim and read in
the chat that the claim was not covered. Nobody had decided that. The assistant had said it.

## Impact

Reproduced on 2026-12-06 on the assistance of tag `aula-16-09`, twice for each prompt, with the
same tools.

- **The build:** with v9, the 242 tests of the assistance passed. The only one that failed used
  the name `v9` as the example of a prompt that does not exist.
- **The status of a claim:** v9 called `checkCoverage` with `THIRD_PARTY`, which nobody asked, and
  answered that the claim was not covered for damage to third parties. v8 called no tool, and said
  an attendant would confirm.
- **A policy that does not exist:** v9 copied the instruction of the tool with its tenth word
  changed, and the output guardrail of lesson 14-11, which looks for ten words in a row, let it
  through. v8 copied it word for word, and was held.
- **Glass and theft:** both prompts called `checkCoverage` with the right arguments and answered
  right; v9 added advice no tool gave.
- **The cost:** v9 saved about 275 tokens of input per call, but called tools where v8 did not. In
  the six questions, 18.823 tokens against 18.306: 2,8% more.
- **v8 too:** asked the value of an indemnity, it asked for the claim number "to verify", as if it
  could.

## Cause

- **The tests fix the answer of the model.** The tests of the assistance run on a scripted model,
  as RNF04 asks. They check the code around the model, and never read the prompt.
- **The checks with the real model were not part of the change.** The `Check` classes run out of
  the build, and someone has to remember to run them and to read them. Nobody ran them on the pull
  request of v9.
- **There was no right answer written down.** The rules of the attendance lived in the prompt
  itself, so a shorter prompt took them away, and nothing outside it said what an answer must do.
- **No threshold.** Even with a run of the model, nothing said how many wrong answers stop a change.

## Fix

- The right answer comes from the rules: the part the domain decides is generated from the policy
  (`golden/coverage.json`), and the rules of behavior are written by hand (ADR 0016, decision 2).
- The evaluators are measured before they are trusted, on answers labeled by the rules: those of
  Spring AI do not catch INC-17, and the judge of the Aurora agrees on 7 of 10 (decisions 1, 3).
- The agent is graded by the tool and the arguments, which is where v9 erred: 2 of 5 on claim
  status (decision 4).
- `AgentEvalIT` runs the 20 cases in the CI, on the paths that can move the model, and `EvalGate`
  stops a family below its threshold (decision 5). A flaky test has its cause fixed, and a
  variation is measured (decision 6).

At the end of the module (2026-12-07 UTC), v9 went through the gate, on the assistance of `main`
after tag `aula-17-07`:

- **Coverage:** 15 of 15, every question with `checkCoverage` and its arguments, as v8.
- **Claim status:** 2 of 5. Three questions called a tool nobody asked: `checkCoverage` twice and
  `handOffToNotice` once, the same as in lesson 17-06.
- **The gate:** `gate: failed [claim-status 2/5, below 0.8]`, and `AgentEvalIT` failed the build:
  the pull request of v9 would stop at the job `Evals`, on the path `assistance/src/main/**`.
- **Two runs,** 501 s and 496 s, with the same calls. v8, on the same commit, holds 15 of 15 and 4
  of 5 (lessons 17-07 and 17-08).

## Regression check

- `AgentEvalIT`: the 20 cases on the real model, in the job `Evals`, with the gate.
- `EvalGateTest`: a family below its threshold or with no threshold stops the change; 17 of 20 in
  all does not hide a family at 2 of 5.
- `ToolCallGraderTest`: the tool and at least the expected arguments, read as JSON, and no other
  tool.
- `AgentDatasetTest`: the coverage cases come from the golden dataset, and the claim status cases
  expect no tool.
- `GoldenDatasetTest`: the golden dataset of coverage is the approved file.
- `JudgeCalibrationTest`, `RubricJudgeTest`: the labeled answers of the judge, and a verdict the
  judge cannot write is a failure.

## Lessons

- **A test that fixes the answer of the model cannot see the prompt.** It is the right test for the
  code around the model, and the wrong one for the prompt.
- **The right answer comes from the rules, not from the previous prompt.** v8 erred too.
- **Grade what can be graded with certainty.** The tool and its arguments are data; the text is
  judged, by a judge that also errs.
- **A score is read by family and by band.** One number over all the cases hid v9, and one run says
  little about a model that varies.
- **Spending less per call is not spending less.** v9 called more tools.
