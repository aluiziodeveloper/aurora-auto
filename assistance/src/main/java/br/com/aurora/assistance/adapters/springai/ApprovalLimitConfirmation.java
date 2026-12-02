package br.com.aurora.assistance.adapters.springai;

import br.com.aurora.assistance.application.AuthorizeRepair;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.model.tool.ToolCallConfirmationPolicy;
import org.springframework.ai.tool.metadata.ToolMetadata;
import org.springframework.ai.util.json.JsonParser;

/**
 * RN02: a call to authorizeRepair waits for an adjuster when the estimate is past the approval limit. The policy reads
 * only which estimate the model named; the amount comes from the claims context (lessons 08-09 and 08-10). The
 * ToolCallingManager of Spring AI takes every bean of this type, together with @Tool(requiresConfirmation).
 */
public final class ApprovalLimitConfirmation implements ToolCallConfirmationPolicy {

    private final AuthorizeRepair authorizeRepair;

    public ApprovalLimitConfirmation(AuthorizeRepair authorizeRepair) {
        this.authorizeRepair = authorizeRepair;
    }

    // The arguments of authorizeRepair, as the model wrote them.
    record Arguments(@Nullable String estimateId) {}

    @Override
    public boolean requiresConfirmation(AssistantMessage.ToolCall toolCall, @Nullable ToolMetadata toolMetadata) {
        if (!RepairTools.AUTHORIZE_REPAIR.equals(toolCall.name())) {
            return false;
        }
        Arguments arguments;
        try {
            arguments = JsonParser.fromJson(toolCall.arguments(), Arguments.class);
        } catch (RuntimeException malformed) {
            // The call does not fit the schema: the manager refuses it before the tool, and nothing is authorized.
            return false;
        }
        return arguments != null
                && arguments.estimateId() != null
                && authorizeRepair.needsAdjuster(arguments.estimateId());
    }
}
