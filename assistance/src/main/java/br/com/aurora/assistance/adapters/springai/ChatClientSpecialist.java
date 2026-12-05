package br.com.aurora.assistance.adapters.springai;

import br.com.aurora.assistance.application.Specialist;
import br.com.aurora.assistance.domain.ClaimCase;
import br.com.aurora.assistance.domain.ClaimPart;
import br.com.aurora.assistance.domain.Finding;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.metadata.ToolMetadata;
import org.springframework.core.io.Resource;

/**
 * A specialist that is an agent (lesson 15-04; D112): its own prompt, only the tools of its part, the claim and what
 * the earlier parts found. The code keeps what each tool answered as the facts of the finding; the model writes the
 * summary next to them. A number that decides comes from a tool, never from the text (lesson 15-02).
 */
public final class ChatClientSpecialist implements Specialist {

    private final ClaimPart part;
    private final ChatClient chat;
    private final ToolCallbackProvider tools;

    public ChatClientSpecialist(
            ClaimPart part, ChatClient.Builder builder, Resource prompt, ToolCallbackProvider tools) {
        this.part = part;
        this.chat = builder.defaultSystem(prompt).build();
        this.tools = tools;
    }

    @Override
    public ClaimPart part() {
        return part;
    }

    @Override
    public Finding analyze(ClaimCase claim, List<Finding> before) {
        Map<String, String> facts = new LinkedHashMap<>();
        ToolCallback[] recorded = Stream.of(tools.getToolCallbacks())
                .map(tool -> new Recorded(tool, facts))
                .toArray(ToolCallback[]::new);
        String summary = chat.prompt()
                .user(message(claim, before))
                .toolCallbacks(recorded)
                .call()
                .content();
        return new Finding(part, facts, Objects.requireNonNullElse(summary, "").strip());
    }

    // The claim as data, and the facts of the earlier parts: the code hands the agent what it needs (D110).
    static String message(ClaimCase claim, List<Finding> before) {
        String earlier = before.isEmpty()
                ? "nenhuma"
                : before.stream()
                        .flatMap(finding -> finding.facts().entrySet().stream()
                                .map(fact -> "- " + finding.part() + ": " + fact.getKey() + " = " + fact.getValue()))
                        .collect(Collectors.joining("\n"));
        return """
                Sinistro %s: apólice %s, placa %s, data do evento %s, situação %s, valor %s, motivos de revisão: %s.
                O que as partes anteriores acharam:
                %s""".formatted(
                        claim.id(),
                        claim.policyNumber(),
                        claim.plate(),
                        claim.eventDate(),
                        claim.status(),
                        claim.amount() == null ? "nenhum" : claim.amount().toPlainString(),
                        claim.reviewReasons().isEmpty() ? "nenhum" : String.join(", ", claim.reviewReasons()),
                        earlier);
    }

    // A tool of the part, whose answer the code keeps under its name.
    private record Recorded(ToolCallback tool, Map<String, String> facts) implements ToolCallback {

        @Override
        public ToolDefinition getToolDefinition() {
            return tool.getToolDefinition();
        }

        @Override
        public ToolMetadata getToolMetadata() {
            return tool.getToolMetadata();
        }

        @Override
        public String call(String input) {
            return keep(tool.call(input));
        }

        @Override
        public String call(String input, @Nullable ToolContext context) {
            return keep(tool.call(input, context));
        }

        private String keep(String answer) {
            facts.put(tool.getToolDefinition().name(), answer);
            return answer;
        }
    }
}
