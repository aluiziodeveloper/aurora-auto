package br.com.aurora.assistance.adapters.springai;

import java.util.ArrayList;
import java.util.List;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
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

    /** A call to a tool, with its arguments in JSON: the ChatClient runs the tool and calls again (lesson 07-04). */
    public record ToolCall(String name, String arguments) implements Reply {}

    public static Reply text(String... parts) {
        return new Text(List.of(parts));
    }

    public static Reply failure(RuntimeException exception) {
        return new Failure(exception);
    }

    public static Reply toolCall(String name, String arguments) {
        return new ToolCall(name, arguments);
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
            case ToolCall tool -> response(tool);
        };
    }

    @Override
    public Flux<ChatResponse> stream(Prompt prompt) {
        return switch (next(prompt)) {
            case Text text -> Flux.fromIterable(text.parts()).map(ScriptedChatModel::response);
            case Failure failure -> Flux.error(failure.exception());
            case ToolCall tool -> Flux.just(response(tool));
        };
    }

    // The options of a model that calls tools, as the Ollama and the OpenAI ones: without them, the ChatClient runs no
    // tool loop, and a tool call comes back as the answer (lesson 07-04).
    @Override
    public ChatOptions getOptions() {
        return ToolCallingChatOptions.builder().build();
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

    private ChatResponse response(ToolCall tool) {
        var call = new AssistantMessage.ToolCall("call-" + prompts.size(), "function", tool.name(), tool.arguments());
        return new ChatResponse(List.of(new Generation(
                AssistantMessage.builder().content("").toolCalls(List.of(call)).build())));
    }
}
