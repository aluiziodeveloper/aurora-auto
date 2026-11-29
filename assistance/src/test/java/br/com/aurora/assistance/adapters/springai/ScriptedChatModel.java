package br.com.aurora.assistance.adapters.springai;

import java.util.ArrayList;
import java.util.List;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import reactor.core.publisher.Flux;

/**
 * A ChatModel that answers what the test wrote, in order, and keeps the prompts it got. No Ollama, no network: the
 * reply of each call is known, so a test can check what the application does with it.
 */
public final class ScriptedChatModel implements ChatModel {

    /** One reply of the script. */
    public sealed interface Reply {}

    /** A text, in the parts a stream gives; a call gets them joined. */
    public record Text(List<String> parts) implements Reply {}

    /** What the provider throws: in a call, thrown; in a stream, the error of the Flux. */
    public record Failure(RuntimeException exception) implements Reply {}

    public static Reply text(String... parts) {
        return new Text(List.of(parts));
    }

    public static Reply failure(RuntimeException exception) {
        return new Failure(exception);
    }

    public static ScriptedChatModel of(Reply... replies) {
        return new ScriptedChatModel(List.of(replies));
    }

    private final List<Reply> script;
    private final List<Prompt> prompts = new ArrayList<>();

    private ScriptedChatModel(List<Reply> script) {
        this.script = script;
    }

    @Override
    public ChatResponse call(Prompt prompt) {
        return switch (next(prompt)) {
            case Text text -> response(String.join("", text.parts()));
            case Failure failure -> throw failure.exception();
        };
    }

    @Override
    public Flux<ChatResponse> stream(Prompt prompt) {
        return switch (next(prompt)) {
            case Text text -> Flux.fromIterable(text.parts()).map(ScriptedChatModel::response);
            case Failure failure -> Flux.error(failure.exception());
        };
    }

    /** The prompts the model got, in order. */
    public List<Prompt> prompts() {
        return List.copyOf(prompts);
    }

    private Reply next(Prompt prompt) {
        prompts.add(prompt);
        if (prompts.size() > script.size()) {
            throw new IllegalStateException("the script has %d %s, and call %d asked: %s"
                    .formatted(
                            script.size(),
                            script.size() == 1 ? "reply" : "replies",
                            prompts.size(),
                            prompt.getUserMessage().getText()));
        }
        return script.get(prompts.size() - 1);
    }

    private static ChatResponse response(String text) {
        return new ChatResponse(List.of(new Generation(new AssistantMessage(text))));
    }
}
