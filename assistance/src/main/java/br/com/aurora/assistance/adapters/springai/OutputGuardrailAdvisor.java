package br.com.aurora.assistance.adapters.springai;

import br.com.aurora.assistance.domain.Answer;
import br.com.aurora.assistance.domain.OutputGuardrail;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisor;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.core.Ordered;
import reactor.core.publisher.Flux;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The output guardrail as an advisor, T17 (lesson 14-11). It sits inside the tool loop, where each round has the whole
 * prompt: the system prompt, and the results of the tools of the turn, whose instruction is written for the model. An
 * answer that repeats them is held: the policyholder reads the answer of the Aurora, a person continues, and the session
 * keeps the answer of the Aurora. In a stream, the parts before the copy is found have gone out; the rest never does.
 */
public final class OutputGuardrailAdvisor implements CallAdvisor, StreamAdvisor {

    private static final System.Logger LOG = System.getLogger(OutputGuardrailAdvisor.class.getName());

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final OutputGuardrail guardrail;

    public OutputGuardrailAdvisor(OutputGuardrail guardrail) {
        this.guardrail = guardrail;
    }

    @Override
    public ChatClientResponse adviseCall(ChatClientRequest request, CallAdvisorChain chain) {
        ChatClientResponse response = chain.nextCall(request);
        String text = textOf(response);
        return text != null && copied(text, request).isPresent()
                ? held(response, Answer.HIDDEN_CONTEXT_HELD.text())
                : response;
    }

    @Override
    public Flux<ChatClientResponse> adviseStream(ChatClientRequest request, StreamAdvisorChain chain) {
        List<String> hidden = hiddenIn(request);
        StringBuilder sent = new StringBuilder();
        AtomicBoolean holding = new AtomicBoolean();
        return chain.nextStream(request).map(part -> {
            // The rest of the stream says nothing; its usage still counts for RN14 (lesson 08-07).
            if (holding.get()) {
                return silenced(part);
            }
            String text = textOf(part);
            if (text == null) {
                return part;
            }
            sent.append(text);
            if (repeated(sent.toString(), hidden).isEmpty()) {
                return part;
            }
            holding.set(true);
            return held(part, "\n\n" + Answer.HIDDEN_CONTEXT_HELD.text());
        });
    }

    private Optional<String> copied(String text, ChatClientRequest request) {
        return repeated(text, hiddenIn(request));
    }

    private Optional<String> repeated(String text, List<String> hidden) {
        Optional<String> run = guardrail.repeatedIn(text, hidden);
        run.ifPresent(
                words -> LOG.log(System.Logger.Level.WARNING, "Answer held, it repeats the hidden context: " + words));
        return run;
    }

    // What the policyholder never wrote and the model reads: the system prompt and the instructions of the tools.
    static List<String> hiddenIn(ChatClientRequest request) {
        List<String> hidden = new ArrayList<>();
        request.prompt().getInstructions().forEach(message -> {
            if (message instanceof SystemMessage system && system.getText() != null) {
                hidden.add(system.getText());
            }
            if (message instanceof ToolResponseMessage tools) {
                tools.getResponses().forEach(result -> instructions(result.responseData(), hidden));
            }
        });
        return hidden;
    }

    // A result of a tool of the Aurora is {"problem": ..., "instruction": ...}; one of an MCP server carries it as the
    // text of its content, JSON inside JSON (lesson 12-02).
    private static void instructions(String data, List<String> found) {
        JsonNode node;
        try {
            node = JSON.readTree(data);
        } catch (JacksonException notJson) {
            return;
        }
        walk(node, found);
    }

    private static void walk(JsonNode node, List<String> found) {
        if (node.isObject()) {
            node.properties().forEach(field -> {
                if (field.getKey().equals("instruction") && field.getValue().isString()) {
                    found.add(field.getValue().asString());
                } else {
                    walk(field.getValue(), found);
                }
            });
        } else if (node.isArray()) {
            node.forEach(item -> walk(item, found));
        } else if (node.isString() && node.asString().strip().startsWith("{")) {
            instructions(node.asString(), found);
        }
    }

    private static @Nullable String textOf(ChatClientResponse response) {
        ChatResponse chat = response.chatResponse();
        return chat == null || chat.getResult() == null
                ? null
                : chat.getResult().getOutput().getText();
    }

    private static ChatClientResponse silenced(ChatClientResponse response) {
        ChatResponse chat = response.chatResponse();
        return chat == null
                ? response
                : response.mutate()
                        .chatResponse(new ChatResponse(List.of(), chat.getMetadata()))
                        .build();
    }

    private static ChatClientResponse held(ChatClientResponse response, String text) {
        ChatResponse chat = response.chatResponse();
        return response.mutate()
                .chatResponse(new ChatResponse(
                        List.of(new Generation(new AssistantMessage(text))),
                        chat == null
                                ? new org.springframework.ai.chat.metadata.ChatResponseMetadata()
                                : chat.getMetadata()))
                .build();
    }

    // Inside the tool loop (HIGHEST_PRECEDENCE + 300), where the results of the tools are in the prompt, and inside the
    // memory of the session (HIGHEST_PRECEDENCE + 1000), which keeps each round as it comes back: at + 400, the session
    // kept the copy, and the next turn read it in the history. Outside the masking of RN04 (LOWEST_PRECEDENCE - 1000),
    // where the answer has the plates back and the prompt has them as written.
    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 1100;
    }

    @Override
    public String getName() {
        return OutputGuardrailAdvisor.class.getSimpleName();
    }
}
