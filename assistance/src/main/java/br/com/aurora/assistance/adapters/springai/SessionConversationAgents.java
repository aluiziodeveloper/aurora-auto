package br.com.aurora.assistance.adapters.springai;

import br.com.aurora.assistance.application.AgentName;
import br.com.aurora.assistance.application.ConversationAgents;
import br.com.aurora.assistance.domain.ConversationId;
import java.util.Optional;
import java.util.Set;
import org.springframework.ai.session.CreateSessionRequest;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.EventType;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.session.SessionService;

/**
 * Adapter: each handoff of a conversation as an event of its session, of the type HANDOFF, like its claim (lesson
 * 12-07). The view that goes to the model takes only the MESSAGE events, so the event never reaches the prompt.
 */
public final class SessionConversationAgents implements ConversationAgents {

    static final EventType HANDOFF = EventType.of("HANDOFF");
    private static final EventFilter HANDOFFS =
            EventFilter.builder().eventTypes(Set.of(HANDOFF)).build();

    private final SessionService sessions;

    public SessionConversationAgents(SessionService sessions) {
        this.sessions = sessions;
    }

    @Override
    public void handedTo(ConversationId conversation, AgentName agent) {
        sessions.findOrCreate(
                CreateSessionRequest.builder().id(conversation.value()).build());
        sessions.appendEvent(SessionEvent.builder()
                .sessionId(conversation.value())
                .type(HANDOFF)
                .payload("agent", agent.name())
                .build());
    }

    // The last handoff is the agent of the conversation.
    @Override
    public Optional<AgentName> of(ConversationId conversation) {
        if (sessions.findById(conversation.value()) == null) {
            return Optional.empty();
        }
        return sessions.getEvents(conversation.value(), HANDOFFS).stream()
                .reduce((first, second) -> second)
                .map(event ->
                        AgentName.valueOf(String.valueOf(event.getPayload().get("agent"))));
    }
}
