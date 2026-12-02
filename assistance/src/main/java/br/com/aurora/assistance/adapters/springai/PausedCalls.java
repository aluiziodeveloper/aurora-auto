package br.com.aurora.assistance.adapters.springai;

import br.com.aurora.assistance.domain.ConversationId;
import java.util.List;
import org.springframework.ai.chat.messages.AssistantMessage;

/**
 * Where the tool calls that wait for an adjuster are answered, for the next turn of the conversation to read (RN02,
 * lesson 08-10). Keeping them for the adjuster to decide is the work of module 15.
 */
@FunctionalInterface
public interface PausedCalls {

    /** Nothing kept: the next turn reads what the session writes by itself. */
    PausedCalls NONE = (conversation, calls) -> {};

    void waiting(ConversationId conversation, List<AssistantMessage.ToolCall> calls);
}
