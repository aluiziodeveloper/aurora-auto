package br.com.aurora.assistance.adapters.springai;

import br.com.aurora.assistance.domain.ConversationId;
import java.util.Objects;
import org.springframework.ai.chat.client.advisor.api.MemoryAdvisor;
import org.springframework.ai.chat.model.ToolContext;

/** The conversation of a tool call: the session advisors put its id in the tool context (lesson 07-04). */
final class ToolConversations {

    private ToolConversations() {}

    // With no id, every conversation would share one key and one claim: nothing goes on without it (12-06).
    static ConversationId of(ToolContext context) {
        return new ConversationId(String.valueOf(Objects.requireNonNull(
                context.getContext().get(MemoryAdvisor.CONVERSATION_ID), "no conversation id in the tool context")));
    }
}
