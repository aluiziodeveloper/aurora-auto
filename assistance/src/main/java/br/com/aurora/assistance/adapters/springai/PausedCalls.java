package br.com.aurora.assistance.adapters.springai;

import br.com.aurora.assistance.domain.ConversationId;
import java.util.List;
import org.springframework.ai.chat.messages.AssistantMessage;

/**
 * Where the tool calls that wait for an adjuster are answered, for the next turn of the conversation to read (RN02,
 * lesson 08-10), and asked of the adjuster in the claims context, where the request outlives the process (lesson
 * 15-09).
 */
@FunctionalInterface
public interface PausedCalls {

    /** Nothing kept: the next turn reads what the session writes by itself. */
    PausedCalls NONE = (conversation, calls) -> {};

    void waiting(ConversationId conversation, List<AssistantMessage.ToolCall> calls);

    /** Before a turn of the conversation, what the adjusters decided since the last one (lesson 15-09). */
    default void beforeTurn(ConversationId conversation) {}

    /** This one, then the other. */
    default PausedCalls andThen(PausedCalls other) {
        PausedCalls first = this;
        return new PausedCalls() {
            @Override
            public void waiting(ConversationId conversation, List<AssistantMessage.ToolCall> calls) {
                first.waiting(conversation, calls);
                other.waiting(conversation, calls);
            }

            @Override
            public void beforeTurn(ConversationId conversation) {
                first.beforeTurn(conversation);
                other.beforeTurn(conversation);
            }
        };
    }
}
