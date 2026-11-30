package br.com.aurora.assistance.adapters.springai;

import java.util.ArrayList;
import java.util.List;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallDecisions;
import org.springframework.ai.model.tool.ToolCallLimitExceededException;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.model.tool.ToolExecutionResult;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.util.json.JsonParser;

/**
 * RN14: the ToolCallingManager of Spring AI, with the limits of spring.ai.tools.limits, and what the model reads of a
 * breached limit in the Aurora's words. Spring AI answers the call past the limit with a fixed message in English, and
 * the session keeps it as the result of the tool: the next turn read it (lesson 08-07). It becomes a ToolResult.Problem,
 * as the other errors of the tools (lesson 08-06).
 */
public final class ToolCallLimitProblems implements ToolCallingManager {

    static final String PROBLEM = JsonParser.toJson(new ToolResult.Problem<>(
            "A pergunta anterior passou do limite de chamadas de ferramenta de um turno, e foi passada a um atendente"
                    + " da Aurora.",
            "Responda à próxima pergunta do segurado normalmente, com as ferramentas de que ela precisar."));

    private final ToolCallingManager manager;

    public ToolCallLimitProblems(ToolCallingManager manager) {
        this.manager = manager;
    }

    @Override
    public List<ToolDefinition> resolveToolDefinitions(ToolCallingChatOptions chatOptions) {
        return manager.resolveToolDefinitions(chatOptions);
    }

    @Override
    public ToolExecutionResult executeToolCalls(Prompt prompt, ChatResponse chatResponse) {
        try {
            return manager.executeToolCalls(prompt, chatResponse);
        } catch (ToolCallLimitExceededException breach) {
            throw inTheAurorasWords(breach);
        }
    }

    @Override
    public ToolExecutionResult executeToolCalls(Prompt prompt, ChatResponse chatResponse, ToolCallDecisions decisions) {
        try {
            return manager.executeToolCalls(prompt, chatResponse, decisions);
        } catch (ToolCallLimitExceededException breach) {
            throw inTheAurorasWords(breach);
        }
    }

    // The result of the call past the limit is the last response of the last message of the partial history.
    private static ToolCallLimitExceededException inTheAurorasWords(ToolCallLimitExceededException breach) {
        ToolExecutionResult partial = breach.getPartialToolExecutionResult();
        List<Message> history = new ArrayList<>(partial.conversationHistory());
        if (history.isEmpty()
                || !(history.getLast() instanceof ToolResponseMessage results)
                || results.getResponses().isEmpty()) {
            return breach;
        }
        List<ToolResponseMessage.ToolResponse> responses = new ArrayList<>(results.getResponses());
        ToolResponseMessage.ToolResponse breached = responses.removeLast();
        responses.add(new ToolResponseMessage.ToolResponse(breached.id(), breached.name(), PROBLEM));
        history.set(history.size() - 1, results.mutate().responses(responses).build());
        var translated = new ToolCallLimitExceededException(
                breach.getToolName(),
                breach.getLimit(),
                ToolExecutionResult.builder()
                        .conversationHistory(history)
                        .returnDirect(partial.returnDirect())
                        .build());
        translated.initCause(breach);
        return translated;
    }
}
