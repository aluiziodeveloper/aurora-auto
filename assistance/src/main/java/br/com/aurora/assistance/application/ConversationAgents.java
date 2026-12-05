package br.com.aurora.assistance.application;

import br.com.aurora.assistance.domain.ConversationId;
import java.util.Optional;

/** Port: the agent a conversation was last handed to. A conversation lasts weeks, longer than the JVM (15-05). */
public interface ConversationAgents {

    Optional<AgentName> of(ConversationId conversation);

    void handedTo(ConversationId conversation, AgentName agent);
}
