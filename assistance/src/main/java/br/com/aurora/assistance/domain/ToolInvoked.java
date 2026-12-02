package br.com.aurora.assistance.domain;

import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Domain event of RN13: a tool call of the assistant, and what came of it. Who: the conversation, until the insured has
 * an identity in module 13, which also fills the scopes. What: the tool, the arguments as the model wrote them, and the
 * id of the call, the key of idempotency of RNF06. When: the moment the round of calls ended. The result: the outcome,
 * and the text the model read, if it read one (lesson 08-11).
 */
public record ToolInvoked(
        ConversationId conversation,
        String toolCallId,
        String tool,
        String arguments,
        Outcome outcome,
        @Nullable String result,
        List<String> scopes,
        Instant at) {

    public enum Outcome {
        /** The tool ran and answered. */
        ANSWERED,
        /** The tool ran and returned a problem, or failed and the failure became one (lesson 08-06). */
        PROBLEM,
        /** The tool did not run: past the limit of calls (RN14), or in a batch that waits for a person. */
        NOT_RUN,
        /** The tool did not run: the call waits for a person to confirm it (RN02). */
        AWAITING_CONFIRMATION
    }

    public ToolInvoked {
        scopes = List.copyOf(scopes);
    }
}
