package br.com.aurora.assistance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import java.time.Duration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Lesson 18-05: each call to the model has a deadline, and a call past it is not made again. In INC-18 the model held
 * each call until the server closed it, and the retry sent it again: the turn took twice the wait (lesson 18-01). Here
 * the model holds for 3 s, and the deadline is 1 s.
 */
@SpringBootTest(properties = "aurora.assistance.model.deadline=1s")
class ModelDeadlineTest {

    static final FakeOllama HELD = FakeOllama.holding(Duration.ofSeconds(3));

    @DynamicPropertySource
    static void theModel(DynamicPropertyRegistry registry) {
        registry.add("spring.ai.ollama.base-url", HELD::url);
    }

    @AfterAll
    static void stop() {
        HELD.close();
    }

    @Autowired
    OllamaChatModel model;

    @Test
    void aCallPastTheDeadlineFailsAtTheDeadlineAndIsNotMadeAgain() {
        long start = System.nanoTime();

        Throwable failure = catchThrowable(() -> model.call(new Prompt("A minha apólice cobre vidros?")));

        Duration took = Duration.ofNanos(System.nanoTime() - start);
        assertThat(failure).as("the failure of the call").isNotNull();
        assertThat(HELD.calls()).as("the calls the model got").hasSize(1);
        assertThat(took).isLessThan(Duration.ofMillis(2500));
    }
}
