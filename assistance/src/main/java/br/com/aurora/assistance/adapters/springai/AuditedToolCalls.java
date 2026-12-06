package br.com.aurora.assistance.adapters.springai;

import br.com.aurora.assistance.application.ToolInvocations;
import br.com.aurora.assistance.domain.ConversationId;
import br.com.aurora.assistance.domain.ToolInvoked;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallConfirmationRequiredException;
import org.springframework.ai.model.tool.ToolCallDecisions;
import org.springframework.ai.model.tool.ToolCallLimitExceededException;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.model.tool.ToolExecutionResult;
import org.springframework.ai.session.advisor.SessionMemoryAdvisor;
import org.springframework.ai.tool.definition.ToolDefinition;

/**
 * RN13: every tool call that reaches the ToolCallingManager becomes a ToolInvoked, whatever came of it: the tool ran,
 * the limit stopped it (RN14), or it waits for an adjuster (RN02). The manager is where the calls run, the one place
 * that sees all of them; the conversation comes in the tool context, where the session advisors put it (lesson 08-11).
 *
 * <p>The ToolInvoked comes when the calls return. A call that does not return leaves nothing in the audit, so the calls
 * also leave a line in the log when they start, and another when they end, with the conversation in the MDC and the
 * trace beside it: the names of the tools and how each ended, never the arguments nor the results, which carry what the
 * policyholder wrote (INC-16, RNF03, lesson 16-06).
 */
public final class AuditedToolCalls implements ToolCallingManager {

    private static final Logger LOG = LoggerFactory.getLogger(AuditedToolCalls.class);

    // The key of the conversation in the MDC: in each line logged while the calls run.
    public static final String CONVERSATION = "conversation";

    private static final String PROBLEM = "{\"problem\"";

    // The same problem from a tool of an MCP server: the client hands the model the content list of the result,
    // with the JSON of the tool as text (lesson 12-02).
    private static final String REMOTE_PROBLEM = "[{\"text\":\"{\\\"problem\\\"";

    private final ToolCallingManager manager;
    private final ToolInvocations invocations;
    private final Clock clock;

    public AuditedToolCalls(ToolCallingManager manager, ToolInvocations invocations, Clock clock) {
        this.manager = manager;
        this.invocations = invocations;
        this.clock = clock;
    }

    @Override
    public List<ToolDefinition> resolveToolDefinitions(ToolCallingChatOptions chatOptions) {
        return manager.resolveToolDefinitions(chatOptions);
    }

    @Override
    public ToolExecutionResult executeToolCalls(Prompt prompt, ChatResponse chatResponse) {
        return audited(prompt, chatResponse, () -> manager.executeToolCalls(prompt, chatResponse));
    }

    @Override
    public ToolExecutionResult executeToolCalls(Prompt prompt, ChatResponse chatResponse, ToolCallDecisions decisions) {
        return audited(prompt, chatResponse, () -> manager.executeToolCalls(prompt, chatResponse, decisions));
    }

    private ToolExecutionResult audited(Prompt prompt, ChatResponse response, Supplier<ToolExecutionResult> calls) {
        ConversationId conversation = conversationOf(prompt);
        List<String> ended = new ArrayList<>();
        long start = System.nanoTime();
        try (MDC.MDCCloseable inTheLog =
                conversation == null ? null : MDC.putCloseable(CONVERSATION, conversation.value())) {
            LOG.info(
                    "Tool calls started: {}",
                    asked(response).stream()
                            .map(AssistantMessage.ToolCall::name)
                            .toList());
            try {
                return audited(prompt, response, calls, ended);
            } finally {
                LOG.info("Tool calls ended in {} ms: {}", (System.nanoTime() - start) / 1_000_000, ended);
            }
        }
    }

    private ToolExecutionResult audited(
            Prompt prompt, ChatResponse response, Supplier<ToolExecutionResult> calls, List<String> ended) {
        ToolExecutionResult result;
        try {
            result = calls.get();
        } catch (ToolCallConfirmationRequiredException pause) {
            // None of the batch ran: the calls the policy stopped wait for a person, the others with them.
            Set<String> waiting = Set.copyOf(pause.getToolCallIds());
            List<AssistantMessage.ToolCall> asked = asked(response);
            List<String> keys = ToolCallDecisions.toolCallKeys(reply(response));
            for (int i = 0; i < asked.size(); i++) {
                boolean waits = i < keys.size() && waiting.contains(keys.get(i));
                publish(
                        prompt,
                        asked.get(i),
                        waits ? ToolInvoked.Outcome.AWAITING_CONFIRMATION : ToolInvoked.Outcome.NOT_RUN,
                        null,
                        ended);
            }
            throw pause;
        } catch (ToolCallLimitExceededException breach) {
            publishAll(prompt, response, breach.getPartialToolExecutionResult().conversationHistory(), ended);
            throw breach;
        }
        publishAll(prompt, response, result.conversationHistory(), ended);
        return result;
    }

    // Each call the model asked for, with the result of the last message of the history, by the id of the call.
    private void publishAll(Prompt prompt, ChatResponse response, List<Message> history, List<String> ended) {
        Map<String, String> results = new HashMap<>();
        if (!history.isEmpty() && history.getLast() instanceof ToolResponseMessage last) {
            last.getResponses().forEach(answer -> results.put(answer.id(), answer.responseData()));
        }
        for (AssistantMessage.ToolCall call : asked(response)) {
            String result = results.get(call.id());
            publish(prompt, call, outcomeOf(result), result, ended);
        }
    }

    private static ToolInvoked.Outcome outcomeOf(@Nullable String result) {
        if (result == null || result.equals(ToolCallLimitProblems.PROBLEM)) {
            return ToolInvoked.Outcome.NOT_RUN;
        }
        return result.startsWith(PROBLEM) || result.startsWith(REMOTE_PROBLEM)
                ? ToolInvoked.Outcome.PROBLEM
                : ToolInvoked.Outcome.ANSWERED;
    }

    private void publish(
            Prompt prompt,
            AssistantMessage.ToolCall call,
            ToolInvoked.Outcome outcome,
            @Nullable String result,
            List<String> ended) {
        ended.add(call.name() + " " + outcome);
        ConversationId conversation = conversationOf(prompt);
        if (conversation == null) {
            return;
        }
        invocations.invoked(new ToolInvoked(
                conversation, call.id(), call.name(), call.arguments(), outcome, result, List.of(), clock.instant()));
    }

    private static @Nullable ConversationId conversationOf(Prompt prompt) {
        if (prompt.getOptions() instanceof ToolCallingChatOptions options
                && options.getToolContext() != null
                && options.getToolContext().get(SessionMemoryAdvisor.SESSION_ID_CONTEXT_KEY) instanceof String id
                && !id.isBlank()) {
            return new ConversationId(id);
        }
        return null;
    }

    private static AssistantMessage reply(ChatResponse response) {
        Generation result = response.getResult();
        return result == null ? AssistantMessage.builder().content("").build() : result.getOutput();
    }

    private static List<AssistantMessage.ToolCall> asked(ChatResponse response) {
        return reply(response).getToolCalls();
    }
}
