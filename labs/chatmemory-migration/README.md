# Lab: from ChatMemory to the Session API

A small assistant that kept its conversations with `ChatMemory` (a `MessageWindowChatMemory` of six
messages on `JdbcChatMemoryRepository`), moved to the Session API the way the Spring AI 2.1 migration
guide says, and the conversations it had already kept, copied to sessions. `ChatMemory` is deprecated
in 2.1 and removed in 3.0.

## Running it

With `ollama` up and the models pulled, inside the `dev` container:

```bash
./mvnw -q -ntp -pl labs/chatmemory-migration spring-boot:run \
    -Dspring-boot.run.arguments="--conversation=c1 --question='Qual é a placa do meu carro?'"
```

The conversations live in an H2 file under `target/lab/`. On start, `ChatMemoryImport` copies each
conversation of `SPRING_AI_CHAT_MEMORY` that is not a session yet; then the question is asked.

## Results (2026-11-30)

Ollama 0.40.16 with 4 CPUs (`num_thread` 4), `qwen3:8b`, temperature 0.

| Step | What happened |
|---|---|
| The tests, written for `ChatMemory` first | Two of four failed on what was expected: the fourth prompt still had the first turn (six messages kept, plus the new question), and the table held only the last six messages, not every one |
| `ChatMemory` on an H2 file, no schema setting | `Table "SPRING_AI_CHAT_MEMORY" not found`: a file is not an embedded database, so the schema needs `initialize-schema=always` |
| Migrated: `TurnCountTrigger(3)` and `lastTurns(3)` | The same window as six messages; only the table test changed, to `AI_SESSION_EVENT`, which keeps every message |
| A conversation kept by `ChatMemory`, asked in after the migration | "não consigo acessar informações como a placa do seu carro": the session memory does not read the old table |
| `ChatMemoryImport` on start | `c1` imported (4 messages) and answered with its plate and address; `c2`, asked in before, left out |
