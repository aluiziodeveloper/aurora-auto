package br.com.aurora.assistance.adapters.springai;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallDecisions;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.model.tool.ToolExecutionResult;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.util.json.JsonParser;

/**
 * A tool the model asked for and the agent does not have (lesson 12-08). Spring AI throws an IllegalStateException, and
 * the policyholder would read an error; here, none of the calls of the request runs, and the model reads why, as a
 * ToolResult.Problem (lesson 08-06). The list of each agent is the one of lesson 12-04.
 */
public final class UnknownToolCalls implements ToolCallingManager {

    private final ToolCallingManager manager;

    public UnknownToolCalls(ToolCallingManager manager) {
        this.manager = manager;
    }

    @Override
    public List<ToolDefinition> resolveToolDefinitions(ToolCallingChatOptions chatOptions) {
        return manager.resolveToolDefinitions(chatOptions);
    }

    @Override
    public ToolExecutionResult executeToolCalls(Prompt prompt, ChatResponse chatResponse) {
        List<String> unknown = unknown(prompt, chatResponse);
        return unknown.isEmpty()
                ? manager.executeToolCalls(prompt, chatResponse)
                : refused(prompt, chatResponse, unknown);
    }

    @Override
    public ToolExecutionResult executeToolCalls(Prompt prompt, ChatResponse chatResponse, ToolCallDecisions decisions) {
        List<String> unknown = unknown(prompt, chatResponse);
        return unknown.isEmpty()
                ? manager.executeToolCalls(prompt, chatResponse, decisions)
                : refused(prompt, chatResponse, unknown);
    }

    // The names the model asked for that are not among the tools of this request.
    private List<String> unknown(Prompt prompt, ChatResponse response) {
        if (!(prompt.getOptions() instanceof ToolCallingChatOptions options)) {
            return List.of();
        }
        Set<String> known = resolveToolDefinitions(options).stream()
                .map(ToolDefinition::name)
                .collect(Collectors.toSet());
        return calls(response).stream()
                .map(AssistantMessage.ToolCall::name)
                .filter(name -> !known.contains(name))
                .distinct()
                .toList();
    }

    // Every call of the request gets the problem: the model asks again for the ones it has.
    private static ToolExecutionResult refused(Prompt prompt, ChatResponse response, List<String> unknown) {
        String problem = JsonParser.toJson(new ToolResult.Problem<>(
                "Este atendimento não tem a ferramenta " + String.join(", ", unknown) + ", e nada foi feito.",
                "Use só as ferramentas que você recebeu. Se nenhuma serve, diga ao segurado o que você pode fazer."));
        AssistantMessage asked = asking(response);
        List<Message> history = new ArrayList<>(prompt.getInstructions());
        history.add(asked);
        history.add(ToolResponseMessage.builder()
                .responses(asked.getToolCalls().stream()
                        .map(call -> new ToolResponseMessage.ToolResponse(call.id(), call.name(), problem))
                        .toList())
                .build());
        return ToolExecutionResult.builder().conversationHistory(history).build();
    }

    private static List<AssistantMessage.ToolCall> calls(ChatResponse response) {
        return asking(response).getToolCalls();
    }

    private static AssistantMessage asking(ChatResponse response) {
        return response.getResults().stream()
                .map(Generation::getOutput)
                .filter(AssistantMessage::hasToolCalls)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("no tool call in the response"));
    }
}
