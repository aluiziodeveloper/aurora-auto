package br.com.aurora.assistance;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Lesson 18-05: with the model past its deadline, the standby model answers, on another server and with a model of its
 * own. The policyholder gets an answer in the deadline and a little more, and not a person later: every agent of the
 * assistance asks the model through the same ChatClient.Builder.
 */
@SpringBootTest(
        properties = {"aurora.assistance.model.deadline=1s", "aurora.assistance.model.standby.model=qwen3:4b-instruct"})
class StandbyModelTest {

    static final FakeOllama HELD = FakeOllama.holding(Duration.ofSeconds(3));
    static final FakeOllama STANDBY = FakeOllama.answering("Sim, a sua apólice cobre vidros.");

    @DynamicPropertySource
    static void theModels(DynamicPropertyRegistry registry) {
        registry.add("spring.ai.ollama.base-url", HELD::url);
        registry.add("aurora.assistance.model.standby.url", STANDBY::url);
    }

    @AfterAll
    static void stop() {
        HELD.close();
        STANDBY.close();
    }

    @Autowired
    ChatClient.Builder builder;

    @Test
    void withTheModelPastItsDeadlineTheStandbyAnswers() {
        long start = System.nanoTime();

        String answer =
                builder.build().prompt("A minha apólice cobre vidros?").call().content();

        Duration took = Duration.ofNanos(System.nanoTime() - start);
        assertThat(answer).isEqualTo("Sim, a sua apólice cobre vidros.");
        assertThat(HELD.calls()).hasSize(1);
        assertThat(STANDBY.calls()).singleElement().asString().contains("\"model\":\"qwen3:4b-instruct\"");
        assertThat(took).isLessThan(Duration.ofMillis(2500));
    }
}
