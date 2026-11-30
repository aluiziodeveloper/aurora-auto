package br.com.aurora.assistance.adapters.springai;

import br.com.aurora.assistance.application.ConversationTokens;
import br.com.aurora.assistance.domain.ConversationId;
import java.util.Set;
import org.springframework.ai.session.CreateSessionRequest;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.EventType;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.session.SessionService;

/**
 * Adapter: the tokens of a conversation as events of its session, of the type TOKENS (RN14, lesson 08-07). The log of
 * the conversation is already kept, in the database of the assistance; the view that goes to the model takes only the
 * MESSAGE events, so the spending never reaches the prompt.
 */
public final class SessionConversationTokens implements ConversationTokens {

    static final EventType TOKENS = EventType.of("TOKENS");

    private static final EventFilter SPENDING =
            EventFilter.builder().eventTypes(Set.of(TOKENS)).build();

    private final SessionService sessions;

    public SessionConversationTokens(SessionService sessions) {
        this.sessions = sessions;
    }

    @Override
    public int spent(ConversationId conversation) {
        if (sessions.findById(conversation.value()) == null) {
            return 0;
        }
        return sessions.getEvents(conversation.value(), SPENDING).stream()
                .mapToInt(event -> event.getPayload().get("tokens") instanceof Number spent ? spent.intValue() : 0)
                .sum();
    }

    @Override
    public void spend(ConversationId conversation, int tokens) {
        sessions.findOrCreate(
                CreateSessionRequest.builder().id(conversation.value()).build());
        sessions.appendEvent(SessionEvent.builder()
                .sessionId(conversation.value())
                .type(TOKENS)
                .payload("tokens", tokens)
                .build());
    }
}
