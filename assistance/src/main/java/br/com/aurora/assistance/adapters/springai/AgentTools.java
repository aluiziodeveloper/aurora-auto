package br.com.aurora.assistance.adapters.springai;

import br.com.aurora.assistance.application.AssistantModelUnavailable;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;

/**
 * The tools of one agent (ADR 0007, decision 5; lesson 12-04): from the tools of the assistant and the tools of the
 * servers of the Aurora, only the ones of its work, by name. A tool a server publishes tomorrow reaches no agent until
 * someone writes its name on the list of one. Without one of the tools it cannot work without, the agent does not
 * answer: the model is not called.
 */
public final class AgentTools implements ToolCallbackProvider {

    private final List<ToolCallback> assistantTools;
    private final ToolCallbackProvider serverTools;
    private final Set<String> allowed;
    private final Set<String> required;

    public AgentTools(
            List<ToolCallback> assistantTools,
            ToolCallbackProvider serverTools,
            Set<String> allowed,
            Set<String> required) {
        this.assistantTools = List.copyOf(assistantTools);
        this.serverTools = serverTools;
        this.allowed = Set.copyOf(allowed);
        this.required = Set.copyOf(required);
    }

    // Asked on every call to the model: the servers list their tools before each use (lesson 11-01).
    @Override
    public ToolCallback[] getToolCallbacks() {
        ToolCallback[] tools = Stream.concat(assistantTools.stream(), Stream.of(serverTools.getToolCallbacks()))
                .filter(tool -> allowed.contains(tool.getToolDefinition().name()))
                .toArray(ToolCallback[]::new);
        Set<String> missing = new TreeSet<>(required);
        Stream.of(tools).map(tool -> tool.getToolDefinition().name()).forEach(missing::remove);
        // A server out of reach: its client leaves its tools out (lesson 12-02), and the model answered with nothing
        // to read. The assistant hands off to a person instead (D78).
        if (!missing.isEmpty()) {
            throw new AssistantModelUnavailable(new IllegalStateException("The agent has no " + missing));
        }
        return tools;
    }
}
