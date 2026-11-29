# ADR 0005: Spring AI behind ports

- **Status:** Accepted
- **Date:** 2026-11-29
- **Module:** 06, Spring AI 2 essentials

## Context

The first assistant of the Aurora was a prompt sent straight to the model, with no data of the
policy. In INC-06 it told a policyholder that the policy covered the windshield, with a
deductible of R$ 500; the policy had no glass cover. Module 06 brings the language models into
the system with Spring AI 2.1: the assistant's answers, the claim notice taken from a message,
and the preliminary report of a damage photo. A model is a collaborator that answers something
different from what a test expects, fails on the network, and comes from a provider that may
change. This record keeps the decisions on where it lives and how far the application trusts it.

## Decision

1. **Spring AI only in `adapters.springai`.** The use cases ask ports of their own application:
   `AssistantModel` and `NoticeExtractor` in `assistance`, `DamagePhotoReader` in `inspection`.
   The domain and the application know no Spring AI class, and `SpringAiPlacementTest` refuses
   any that gets there.
2. **A model that fails hands the policyholder off.** The adapters turn the failures of each
   provider into `AssistantModelUnavailable`, and `AnswerQuestion` answers with `Answer.HAND_OFF`:
   a person takes the conversation, and nothing is made up in its place. Spring AI retries once,
   after 500 ms, instead of its default of ten attempts.
3. **Every option of the model is in the configuration.** Temperature 0, seed 42, thinking off and
   `num-thread` from the container quota, in `application.yaml`. Spring AI 2 sends no temperature
   of its own.
4. **Prompts are versioned files, chosen by configuration.** `prompts/assistant-system-v1.st` is
   the prompt of INC-06; `v2` tells the model it has no policy data. Changing a prompt is a pull
   request, measured on the model before it is chosen.
5. **A structured answer is checked three times.** Against the schema, with `validateSchema()`
   and the patterns of the plate and the policy number; against the message, which must have
   the value; and against today, in the domain, where no claim happens in the future.
6. **The damage photo goes to a model that sees.** `qwen3-vl:4b-instruct`, the photo as `Media`,
   the schema in the `format` of the Ollama, and every field required: an optional field is a
   field the model skips. The report is preliminary, and the inspection decides.
7. **RN04 is a domain rule applied by an advisor.** `PersonalDataMask` turns the CPF, CNH, phone
   and e-mail into placeholders and the plate into a pseudonym that comes back in the answer,
   however the model writes it. `MaskingAdvisor` applies it to the blocking and to the streamed
   call, next to the model (`LOWEST_PRECEDENCE - 1000`), and a `ChatClientBuilderCustomizer`
   puts it in every `ChatClient` of the assistant.
8. **The answer streams through the port as parts.** `AssistantModel.answer(question, parts)`
   takes a `Consumer<String>`; the `Flux` stays in the adapter. The mask holds back the end of a
   part while it may still be the start of a pseudonym.
9. **The provider is configuration.** `spring.ai.model.chat` picks the Ollama API, the default,
   or the OpenAI API; the other kinds of model are set one by one, or each starter turns on all
   of its own.
10. **The port has a contract.** `AssistantModelContract` runs on `ScriptedChatModel` in the
    build, and on each real provider outside of it (`ProviderContractCheck`), with the time each
    one declares. It checks the shape of the answer, never its text.

## Measurements

Taken in the module 06 lessons, in the `dev` container (JDK 25.0.4.1), with the Ollama of the
compose on 4 CPUs.

| What | Result | Lesson, date |
|---|---|---|
| INC-06 through the `ChatClient`, temperature 0 | Three equal answers, all wrong; with no temperature set, the 0.6 of the model file | 06-03, 2026-11-28 |
| The model out of reach, default retry | 10 more attempts, about 22 minutes; with one more attempt, the hand-off in under 3 s | 06-04, 2026-11-28 |
| Prompt `v1` against `v2`, 8 questions that need policy data | `v1` stated a fact in 6 of 8, `v2` in 0 of 8; by reading, `v1` was wrong in all 8 | 06-06, 2026-11-28 |
| The notice taken with `entity()` | 22 of 24 fields right with `v1`; 24 of 24 with `v2` and the blank field handled | 06-07, 2026-11-29 |
| The notice with the schema checked | From 30 to 39 fields right; the field the model completes, dropped in the code | 06-08, 2026-11-29 |
| An optional field in the photo schema | The model left `areas` out | 06-09, 2026-11-29 |
| The 20 damage photos | 20 of 20 by the criterion of P8, 14 of 20 with no extra area; about 57 s a photo | 06-09, 2026-11-29 |
| The masking advisor before the schema validation | 4 calls to the model instead of 1: the validation saw `PLACA-1` | 06-10, 2026-11-29 |
| The pseudonym as the model wrote it | `PLACA1` in 17 of 30 answers; 42 of 42 fields in 14 calls once restored either way | 06-10, 2026-11-29 |
| The masking advisor in a stream, as a `CallAdvisor` only | The CPF reached the model | 06-11, 2026-11-29 |
| The pseudonym in a stream | `PL`, `ACA`, `-`, `1`: four parts | 06-11, 2026-11-29 |
| Streaming, model loaded | First part after 2.1 s, whole answer after 11.8 s | 06-11, 2026-11-29 |
| The OpenAI API of the Ollama, thinking on | 108 tokens and 58.5 s to say good morning; the application timed out | 06-11, 2026-11-29 |
| The OpenAI API, `reasoning-effort: none` | The same answer, after 32.9 s; the Ollama API with 20 threads, 130.5 s | 06-11, 2026-11-29 |
| The port contract on the OpenAI API | 2 of 4 failed: `OpenAIIoException` in a call, wrapped in a `CompletionException` in a stream | 06-12, 2026-11-29 |
| Prompt `v1` against `v2`, again | `v1` 6 of 8, `v2` 0 of 8; one `v1` answer changed from "covers" to "is not covered" | 06-13, 2026-11-29 |

## Alternatives rejected

- **The provider's SDK in the use case.** The use case would test only against the network, and
  a change of provider would be a rewrite.
- **The `ChatClient` as the port.** It is an adapter detail: a use case that gets one can build
  any prompt, and no test can say what the application sends.
- **Masking first in the advisor chain.** It looked like the safe place, and it cost three more
  calls to the model per message: the schema validation ran inside it and saw the pseudonym.
- **`ChatClientCustomizer`.** Deprecated since Spring AI 2.0, for removal;
  `ChatClientBuilderCustomizer` does the same.
- **The OpenAI API as the default.** It works with the same code, but `think` and `num_thread`
  are options of the Ollama API: one became `reasoning-effort`, the other is lost, and the answer
  took almost three times as long.
- **The text of the answer in the contract.** A real model writes another one in each version;
  checking it belongs to an evaluation with a threshold (module 17), not to a test that passes or
  fails.

## Consequences

- The model is replaceable in a test with a lambda or a `ScriptedChatModel`, and the use cases
  test in milliseconds. The scripted failures are copied from a run of each provider, and the
  contract is run again on each change of provider, Spring AI or SDK.
- INC-06 is mitigated, not solved: the assistant no longer states what it does not know, but it
  cannot yet answer with the data of the policy. The `checkCoverage` tool, in module 08, does.
- The automatic criterion of the prompt measurement misses inventions that only reading finds:
  a phone number, a site, a claim status. Module 17 measures with evaluations.
- Each kind of model of each starter on the class path must be chosen in the configuration, or
  a new starter breaks the start of the application.
- The masking is a set of patterns. A personal data written in a form they do not know reaches
  the model; each new form is a test in `PersonalDataMaskTest`.
