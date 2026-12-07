# INC-18: The model out of the air on the holiday

- **Date:** 2026-12-07
- **Module:** 18, production
- **Status:** Resolved. Each call to the model has a deadline, the retry does not repeat a call
  that ran out of time, a failed call goes to a standby model on another server, and the health of
  the assistance says when the model does not answer (ADR 0017). The standby takes one call at a
  time, and was never evaluated.
- **Reproduction:**
  - lesson 18-01: a probe outside the repository, on the assistance of tag `aula-17-09`, with the
    beans of the application and the policy server of the tests; in place of Ollama, a server of
    the probe that takes each `POST /api/chat`, holds it and closes it with no answer;
  - lesson 18-05: the same probe, with the deadline, the standby and the breaker;
  - lesson 18-10: the same probe, measured again, on the assistance of `main` after tag
    `aula-18-09`, with the standby on its own server, `ollama-standby` of `compose.system.yaml`.

## Summary

A long holiday, the roads full, many policyholders reporting claims and asking about their
policies. In the middle of the morning, the server of the model stopped answering. The process was
up, and the port was open, but no answer came out.

In the chat, the policyholders wrote and waited. Minutes later, some read "Não consegui responder
agora", and others gave up before. The team on call heard of it by phone, when the queue of the
call center filled. Nothing in the Aurora had said the model was not answering.

## Impact

Reproduced on 2026-12-07 on the assistance of tag `aula-17-09`, eight policyholders asking the same
question at the same time, each in a new conversation.

- **Every turn waited for the model, with no ceiling:** with the server holding 120 s, each turn
  ended in 241,4 s; with 300 s, in 601,5 s. All eight ended together, with the hand-off to a
  person.
- **The retry doubled the wait:** 16 calls reached the model, two per turn. The retry of lesson
  06-04, made for a fast error, sent the second call to the same server, which held it again.
- **The log misled:** "Retry error. Retry count" went from 1 to 8, one per conversation, from a
  single counter that Spring AI creates with its bean and never resets.
- **Nothing said where:** at 60 s, seven lines of log, none about the model; only a thread dump
  showed the turn waiting inside `MaskingAdvisor`.
- **The model out of the air was handled:** with the port closed, `ModelUnavailableIT` handed the
  policyholder off in seconds. The case of the holiday was the other one: the model that answers
  the phone and says nothing.

## Cause

- **No deadline.** No call to the model had a maximum time chosen by the Aurora; the turn took as
  long as the other side held it.
- **A retry that did not know about time.** It helps on a fast error and doubles a slow one.
- **No health.** No module had the actuator, and nothing from outside said the model did not
  answer.
- **No alternative.** When the model did not answer, the only way was a person, and only after the
  wait.

## Fix

- Each call to the model has a deadline of 60 s, chosen from the 3.491 calls of the course (1,5%
  took longer), and the retry does not repeat a call that ran out of time (ADR 0017, decision 4).
- `StandbyChatModel` sends a failed call to a smaller model on another server, and the next calls
  go straight to it for 5 min; in production the standby is required (decision 4).
- `/actuator/health` of the assistance has the component `model`: the held model shows as down in
  2,15 s, with the reason, while liveness and readiness stay up (decision 3).

At the end of the module (2026-12-07 UTC), the probe of lesson 18-05 ran again on the assistance of
`main` after tag `aula-18-09`, the model holding each call 300 s, the standby `qwen3:4b-instruct`
on its own Ollama:

- **First run, the standby just started:** 3 of 8 answered by the standby, in 132,8 to 140,5 s; 5
  handed off to a person at 120,9 s, the deadline of the model and the deadline of the standby. In
  the log of the standby, the first three calls answered in 45 to 57 s, waiting in its queue, and
  the next four were cut at 60 s.
- **Second run:** 8 of 8 answered by the standby, in 111,6 to 138,2 s, "A apólice AUR-2026-000123
  não cobre a troca de vidros", which is right: the policy has collision only.
- **Against the holiday:** 601,5 s and all to a person before; now a turn has a ceiling of about
  two deadlines, and the answer comes from the standby when its queue allows.

## Regression check

- `ModelDeadlineTest`: a held call ends at the deadline, once, with no retry.
- `StandbyModelTest`, `StandbyChatModelTest`: a failed call goes to the standby, and the next ones
  go straight to it while the breaker is open.
- `HealthTest`: the model that does not answer in 2 s is down, with the reason; liveness and
  readiness do not depend on it.
- `GracefulShutdownTest`: a question in progress is answered when the application leaves.
- `ModelUnavailableIT`: the closed port still hands off in seconds.
- `ProductionProfileTest` (assistance): in production, the standby has no default.

## Lessons

- **Test the slow failure, not only the fast one.** The closed port was covered; the server that
  holds was not.
- **A retry needs a deadline.** Without one, it multiplies the wait and the load on a server that
  is already in trouble.
- **The deadline comes from a measurement.** A cold model took 54 s in lesson 16-09 and 123 s in
  the CI of lesson 17-07; too short a deadline turns a cold model into a held one.
- **A standby has a capacity.** One call at a time, eight policyholders at once: the queue is the
  new limit, and a standby just started does worse.
