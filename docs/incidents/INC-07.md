# INC-07: The policyholder who had to tell everything again

- **Date:** 2026-11-29
- **Module:** 07, Sessions and memory
- **Status:** Mitigated; the facts of the claim come from the tools of module 08
- **Reproduction:** lesson 07-01, a probe outside the repository on the Ollama of the compose; after
  the mitigation, `RecallCheck` (lesson 07-04)

## Summary

A policyholder hit the car on Avenida Paulista and wrote everything in the first message: the
address, the plate, the policy, that the car would not start and that a tow truck was needed.
Over the following days came the questions of someone waiting. Asked what had been given at the
start, the assistant asked for it again, and added that, for security, the Aurora does not keep
plates or addresses. The Aurora does: they are in the claim notice.

## Impact

Reproduced with prompt `v2` of module 06, `qwen3:8b`, temperature 0 and a context of 4,096
tokens, on the Ollama of the compose:

- Each message alone: the second question did not know the first one.
- The whole history on every turn: 264 tokens on turn 1, 2,676 on turn 26, about 100 more a
  turn. From turn 41 the request passed the window; the Ollama cut the start of the
  conversation with no error, and a turn took 170 to 208 s.
- On turn 45, with the first message out of the window and the answer of turn 26, which
  repeated the plate, taken out of the history: "não armazenamos dados sensíveis como
  placa de veículo ou endereços", "basta informar os dados novamente". The forgetting, the
  request to tell it again, and a made-up rule of the Aurora to explain it.

## Cause

- **The application sent each message alone.** The model never got the first one.
- **The obvious fix depends on a window the provider cuts in silence.** The cost grows every
  turn, and past the window the conversation loses its start with no error.
- **No test asked, turns later, what the policyholder said at the start.** The first assistant
  was tried with one question at a time.

## Fix

- The conversation is a session of the Session API, behind the port, with the id required on
  every call (lesson 07-02), kept in PostgreSQL (lesson 07-04).
- The view is cut by a rule of the Aurora: past 10 turns, the last 6 stay, and a summary stands
  for the rest (lesson 07-03).
- The model can search the whole log with `conversation_search`, and prompt `v3` tells it so
  (lesson 07-04).
- Every source of the prompt is masked: the kept answers, the summary, the tool results.

The measurement of lesson 07-04, run again at the end of the module (2026-11-30), with `v3`, in
a new conversation that went past the view, and a new JVM to ask:

```
--- after the restart: 25 events in the log
    call: 1540 tokens, 11390 ms
> Qual é a placa do meu carro e o endereço onde ele estava, que eu informei na primeira mensagem?
A placa do seu carro é BRA2E19 e o endereço onde ele estava é RUA EXEMPLO, 123.
```

The same result as in lesson 07-04: the conversation outlived the restart, the plate was right
because the assistant had repeated it in its answers, and the model did not call the search; the
address was made up. The requests had other sizes (1,852 tokens on turn 11, against 1,803), so
the answers were not the same ones, and the outcome was.

That is why INC-07 is mitigated and not solved. What the policyholder said lives in the log, and
the last turns reach the model; what left the view comes back only if the model searches, with
the right word. The plate, the address and the status of the tow truck are data of the claim,
and reach the model through the tools of module 08.

## Regression check

- `ConversationWindowTest`: the view keeps whole turns, and the log keeps every message.
- `MaskingWiringTest`, `MaskedSummaryTest` and `ConversationSearchTest`: no source of the prompt
  takes the real plate to the model.
- `SessionRepositoryIT`: the conversation is rows of `ai_session_event`, read by another instance.
- Outside the build, `CompactionCheck` and `RecallCheck`: the conversation on the model, before a
  prompt, a model or the compaction changes.

## Lessons

- What the policyholder said is a data of the Aurora, kept by the Aurora; what the model sees of
  it is a rule of the Aurora, with a test.
- Remembering is not knowing: the view forgets by rule, the summary forgets slowly and keeps
  inventions, and the search finds the word the model chose.
- Each new way into the prompt is a new way for personal data to reach the provider, and needs
  its own test.
