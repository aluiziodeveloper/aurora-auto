package br.com.aurora.assistance.adapters.springai;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.retry.NonTransientAiException;
import org.springframework.ai.retry.TransientAiException;
import org.springframework.web.client.RestClientException;
import reactor.core.publisher.Flux;

/**
 * The model, and a standby model on another server (lesson 18-05). A call the model fails, past its deadline or out of
 * reach, goes to the standby, with the name of the standby model in place of the name of the model: the rest of the
 * prompt, the tools included, goes as it was. Every agent of the assistance asks the model through the same
 * ChatClient.Builder, and so every one of them has the standby. Once the model failed, the calls go straight to the
 * standby for a while (away): each round of the tool loop is a call, and each one would wait the deadline again.
 * Streaming has no standby: the parts already shown would be shown again.
 */
public final class StandbyChatModel implements ChatModel {

    private static final System.Logger LOG = System.getLogger(StandbyChatModel.class.getName());

    private final ChatModel model;
    private final ChatModel standby;
    private final String standbyModel;
    private final Duration away;
    private final Clock clock;
    // Until when the calls go straight to the standby: the model failed, and is asked again after away.
    private volatile Instant awayUntil = Instant.MIN;

    public StandbyChatModel(ChatModel model, ChatModel standby, String standbyModel, Duration away, Clock clock) {
        this.model = model;
        this.standby = standby;
        this.standbyModel = standbyModel;
        this.away = away;
        this.clock = clock;
    }

    @Override
    public ChatResponse call(Prompt prompt) {
        if (clock.instant().isBefore(awayUntil)) {
            return standby.call(onTheStandby(prompt));
        }
        try {
            return model.call(prompt);
        } catch (RestClientException | TransientAiException | NonTransientAiException failure) {
            awayUntil = clock.instant().plus(away);
            LOG.log(
                    System.Logger.Level.WARNING,
                    "The model failed, the standby " + standbyModel + " answers until " + awayUntil + ": "
                            + failure.getMessage());
            return standby.call(onTheStandby(prompt));
        }
    }

    private Prompt onTheStandby(Prompt prompt) {
        ChatOptions options = prompt.getOptions();
        ChatOptions.Builder<?> standbyOptions = options == null ? ChatOptions.builder() : options.mutate();
        return new Prompt(
                prompt.getInstructions(), standbyOptions.model(standbyModel).build());
    }

    @Override
    public Flux<ChatResponse> stream(Prompt prompt) {
        return model.stream(prompt);
    }

    // getOptions, and not getDefaultOptions: the ChatClient reads this one (lesson 07-04).
    @Override
    public ChatOptions getOptions() {
        return model.getOptions();
    }
}
