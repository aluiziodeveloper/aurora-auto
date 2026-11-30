# ADR 0006: The conversation as a session

- **Status:** Accepted
- **Date:** 2026-11-30
- **Module:** 07, Sessions and memory

## Context

At the end of module 06 the assistant sent each message to the model alone. In INC-07 a
policyholder gave the plate, the address and the policy in the first message and, days later,
was asked to give them again, with a made-up rule of the Aurora as the reason. Sending the whole
conversation on every turn works until the request passes the context window of the model: the
Ollama then cuts the start of the conversation, with no error. A claim conversation lasts from
before the notice to the repair, and no window holds all of it. Module 07 keeps the conversation
with the Session API of Spring AI 2.1. This record keeps the decisions on where it lives, what
the model sees of it, and how far the application trusts what the model remembers.

## Decision

1. **The conversation is a session behind the port.** `AssistantModel` and `AnswerQuestion` take
   a `ConversationId`, required on every call. The adapter keeps each conversation as a session:
   a log of events that only grows. The session advisors go only into the `ChatClient` of the
   assistant: the notice extraction reads one message and has no conversation.
2. **Everything in the prompt is masked, whatever its source.** The log keeps the answers as the
   policyholder read them, with the plates restored, and the tool results carry what the tool
   read. `MaskingAdvisor` masks the user messages, the assistant messages and the
   `ToolResponseMessage`s; `MaskingChatModel` masks the calls with no `ChatClient`, as the
   summary.
3. **The active view is cut by turns, by a rule of the Aurora.** `TurnCountTrigger` with
   `max-turns` 10 and `WindowCompactionStrategy` with `keep-turns` 6, in `application.yaml`.
   A turn is kept whole: a question never loses its answer.
4. **The summary stays on, and nothing depends on it.** The `ChatModelSummarizer` writes a summary
   of the cut turns, through `MaskingChatModel`. It keeps the subject of the conversation, not
   its details. What the Aurora states comes from its data, never from the summary.
5. **The log lives in PostgreSQL.** `JdbcSessionRepository`, from
   `spring-ai-starter-model-session-jdbc`, one row of `ai_session_event` per event, with
   `initialize-schema: always`: outside an embedded database, the schema is created only so.
   The tests that start the application use an H2 in memory; `SessionRepositoryIT` uses the
   PostgreSQL of Testcontainers.
6. **The model can search the whole log.** `SessionRecallTools` is a default tool of the
   assistant, `conversation_search`, with the session id in the tool context. Prompt `v3` says
   the conversation is kept and names the tool.
7. **No `ChatMemory`.** It is deprecated in 2.1, for removal in 3.0, and its repository keeps only
   the window. An application that has it migrates with the official table, and copies the kept
   conversations before the new version answers the first question: the two stores do not share
   tables (`labs/chatmemory-migration`).

## Measurements

Taken in the module 07 lessons, in the `dev` container (JDK 25.0.4.1), with the Ollama of the
compose on 4 CPUs, `qwen3:8b` at temperature 0.

| What | Result | Lesson, date |
|---|---|---|
| Each message alone | The second question did not know the first one | 07-01, 2026-11-29 |
| The whole history on every turn | 264 tokens on turn 1, 2,676 on turn 26; past the window of 4,096 from turn 41, cut with no error, 170 to 208 s a turn | 07-01, 2026-11-29 |
| The answers of the log back in the prompt | `BRA2E19` reached the model until the advisor masked the assistant messages | 07-02, 2026-11-29 |
| The session through the use case | The plate remembered, and "the tow truck was already sent", made up | 07-02, 2026-11-29 |
| The window alone, 45 turns | The request between 771 and 1,308 tokens after the first cut, against 4,092 with no rule; the plate unknown on turns 26 and 45 | 07-03, 2026-11-30 |
| The summary through the `ChatModelSummarizer` | `BRA2E19` in the request to the summarizer, until `MaskingChatModel` | 07-03, 2026-11-30 |
| The window with the summary, 45 turns | Between 894 and 1,393 tokens; 50 to 69 s more on each cut; the plate lost from summary to summary, and a made-up tow time kept as a fact | 07-03, 2026-11-30 |
| The conversation in PostgreSQL | One row per message; another instance read it; 25 events after a restart | 07-04, 2026-11-30 |
| The tool result | `BRA2E19` reached the model until the advisor masked `ToolResponseMessage` | 07-04, 2026-11-30 |
| The tool schema in every request | 555 tokens on turn 1, against 263 with no tool | 07-04, 2026-11-30 |
| Prompt `v2`, the plate out of the view | "No access to the plate", no search | 07-04, 2026-11-30 |
| Prompt `v3` | The plate right without a search, repeated in 12 of 15 assistant messages; the address made up | 07-04, 2026-11-30 |
| The search asked for in words | `conversation_search` for "endereço" found the made-up address, and the model confirmed it; the first message has no such word | 07-04, 2026-11-30 |
| `ChatMemory`, window of 6 messages | The 6 kept and the new question in the prompt; the table kept only the window | 07-05, 2026-11-30 |
| A `ChatMemory` conversation after the migration | Not read by the sessions; copied by `ChatMemoryImport`, it came back with the plate and the address | 07-05, 2026-11-30 |

## Alternatives rejected

- **The whole conversation on every turn.** It grows about 100 tokens a turn, and past the window
  the provider cuts it with no error (lesson 07-01).
- **A model with a larger window.** It postpones the cut and makes every turn cost more.
- **The session advisors in the `ChatClientBuilderCustomizer`.** Every `ChatClient` would need a
  conversation id, and the notice extraction has none.
- **Masking only the questions.** The log gives the answers back with the plates restored.
- **The summary as the memory of the case.** It loses details and keeps inventions.
- **`ChatMemory`.** Deprecated, and its repository deletes what leaves the window.

## Consequences

- A conversation outlives a restart and is read by any instance, and the request has a ceiling
  that the configuration sets and a test checks (`ConversationWindowTest`).
- The model does not search on its own, even with `v3`; the search is literal, finds the word and
  not the subject, and returns what the assistant said too, inventions included. Facts of the
  claim come from the tools of module 08; a search by meaning needs the embeddings of module 09.
- The log keeps the messages in plain text, the real plate included, in `ai_session_event`. RN04
  covers what goes to the provider; how long a conversation is kept has no rule yet.
- Every request carries the tool schema, about 290 tokens.
- The checks on the model stay outside the build (`CompactionCheck`, `RecallCheck`) and take
  minutes; they run when a prompt, a model or the compaction changes.
