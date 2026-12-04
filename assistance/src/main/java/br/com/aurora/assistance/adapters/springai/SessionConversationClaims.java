package br.com.aurora.assistance.adapters.springai;

import br.com.aurora.assistance.application.ConversationClaims;
import br.com.aurora.assistance.domain.ConversationId;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.ai.session.CreateSessionRequest;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.EventType;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.session.SessionService;

/**
 * Adapter: the claim of a conversation as an event of its session, of the type CLAIM, like the tokens of RN14 (lesson
 * 08-07). The view that goes to the model takes only the MESSAGE events, so the event never reaches the prompt.
 */
public final class SessionConversationClaims implements ConversationClaims {

    static final EventType CLAIM = EventType.of("CLAIM");
    private static final EventFilter CLAIMS =
            EventFilter.builder().eventTypes(Set.of(CLAIM)).build();

    private final SessionService sessions;

    public SessionConversationClaims(SessionService sessions) {
        this.sessions = sessions;
    }

    @Override
    public void reported(ConversationId conversation, UUID claim) {
        sessions.findOrCreate(
                CreateSessionRequest.builder().id(conversation.value()).build());
        sessions.appendEvent(SessionEvent.builder()
                .sessionId(conversation.value())
                .type(CLAIM)
                .payload("claim", claim.toString())
                .build());
    }

    // RN10 gives one claim per conversation; the last event is the one.
    @Override
    public Optional<UUID> of(ConversationId conversation) {
        if (sessions.findById(conversation.value()) == null) {
            return Optional.empty();
        }
        return sessions.getEvents(conversation.value(), CLAIMS).stream()
                .reduce((first, second) -> second)
                .map(event -> UUID.fromString(String.valueOf(event.getPayload().get("claim"))));
    }
}
