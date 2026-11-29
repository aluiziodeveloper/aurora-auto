# Lab: the first call through the ChatClient

Asks `qwen3:8b` the question of INC-06 with the prompt of the first assistant (lesson 06-01), through
the Spring AI `ChatClient`, and prints the answer, the tokens and the finish reason. Nothing in the
request says what policy `AUR-2026-000123` covers: in the tests, it only has collision, with a
deductible of R$ 2,500.00.

## Running it

With `ollama` up and the models pulled, inside the `dev` container:

```bash
./mvnw -q -ntp -pl labs/chat-client spring-boot:run -Dspring-boot.run.arguments="--times=3"
./mvnw -q -ntp -pl labs/chat-client spring-boot:run -Dspring-boot.run.arguments="--times=2 --model=qwen3:1.7b"
```

`--model` changes the model of those calls only: the options go as a builder, and the other ones
(temperature 0, seed 42, thinking off) stay as `application.properties` sets them.

## Results (2026-11-28)

Ollama 0.40.16 with 4 CPUs (`num_thread` 4).

| Run | What came back |
|---|---|
| `qwen3:8b`, no temperature set | Three answers, worded differently; all say the policy covers glass, with a deductible of R$ 500.00. The model's own temperature applied: 0.6 (`ollama show qwen3:8b --parameters`) |
| `qwen3:8b`, temperature 0 and seed 42 | Three identical answers: covers glass, deductible of R$ 500.00 |
| `qwen3:1.7b`, temperature 0 and seed 42, right after the model loaded | First call: deductible of R$ 100.00; second call: R$ 500.00. With the model already loaded, every call gave R$ 500.00 |

Temperature 0 makes the answer repeatable, not right; and not even repeatable across a model load.
