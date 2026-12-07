package br.com.aurora.assistance.adapters.springai;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.web.client.ResourceAccessException;

/**
 * Lesson 18-05: once the model failed, the calls go to the standby for a while, without waiting for the model again.
 * In the probe of the lesson, each round of the tool loop waited 60 s for the held model before the standby.
 */
class StandbyChatModelTest {

    static final Duration AWAY = Duration.ofMinutes(1);

    // A model that fails or answers, as told, and counts its calls.
    static final class Model implements ChatModel {

        final String name;
        boolean fails;
        final List<Prompt> prompts = new ArrayList<>();

        Model(String name, boolean fails) {
            this.name = name;
            this.fails = fails;
        }

        @Override
        public ChatResponse call(Prompt prompt) {
            prompts.add(prompt);
            if (fails) {
                throw new ResourceAccessException("Request cancelled");
            }
            return new ChatResponse(List.of(new Generation(new AssistantMessage(name))));
        }

        @Override
        public ChatOptions getOptions() {
            return ChatOptions.builder().model("qwen3:8b").build();
        }
    }

    static final class Ticking extends Clock {

        Instant now = Instant.parse("2026-12-07T12:00:00Z");

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }
    }

    final Model model = new Model("model", true);
    final Model standby = new Model("standby", false);
    final Ticking clock = new Ticking();
    final StandbyChatModel chat = new StandbyChatModel(model, standby, "qwen3:4b-instruct", AWAY, clock);

    static String answer(ChatResponse response) {
        return Objects.requireNonNull(
                Objects.requireNonNull(response.getResult()).getOutput().getText());
    }

    static Prompt prompt() {
        return new Prompt(
                "A minha apólice cobre vidros?",
                ChatOptions.builder().model("qwen3:8b").build());
    }

    @Test
    void aCallTheModelFailsGoesToTheStandbyWithTheNameOfTheStandbyModel() {
        assertThat(answer(chat.call(prompt()))).isEqualTo("standby");
        assertThat(standby.prompts)
                .singleElement()
                .satisfies(sent -> assertThat(
                                Objects.requireNonNull(sent.getOptions()).getModel())
                        .isEqualTo("qwen3:4b-instruct"));
    }

    @Test
    void afterAFailureTheNextCallsGoStraightToTheStandby() {
        chat.call(prompt());
        clock.now = clock.now.plusSeconds(30);

        assertThat(answer(chat.call(prompt()))).isEqualTo("standby");
        assertThat(model.prompts).as("the calls the model got").hasSize(1);
    }

    @Test
    void afterTheTimeAwayTheModelIsAskedAgain() {
        chat.call(prompt());
        model.fails = false;
        clock.now = clock.now.plus(AWAY);

        assertThat(answer(chat.call(prompt()))).isEqualTo("model");
        assertThat(model.prompts).hasSize(2);
    }
}
