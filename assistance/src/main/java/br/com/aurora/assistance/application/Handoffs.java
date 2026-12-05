package br.com.aurora.assistance.application;

import br.com.aurora.assistance.domain.ConversationId;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The handoffs the models asked for in a turn, by conversation, until the use case takes them, like the receipts of the
 * notice agent (lesson 12-06). The model asks; the code hands the conversation off (lesson 15-05).
 */
public final class Handoffs {

    private final Map<ConversationId, AgentName> asked = new ConcurrentHashMap<>();

    public void ask(ConversationId conversation, AgentName to) {
        asked.put(conversation, to);
    }

    public Optional<AgentName> take(ConversationId conversation) {
        return Optional.ofNullable(asked.remove(conversation));
    }
}
