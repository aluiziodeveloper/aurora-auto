package br.com.aurora.assistance.adapters.springai;

import br.com.aurora.assistance.domain.ConversationId;
import java.util.List;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.session.SessionService;
import org.springframework.ai.util.json.JsonParser;

/**
 * The calls that wait for an adjuster, answered in the session with a problem of the Aurora. Before a new turn, the
 * session answers a call with no result with "No result was recorded for this tool call.", in English, and leaves
 * alone a call that already has one (SessionTurnAdvisor). In the prototype, the model read that text and said the
 * repair was not authorized (P5).
 */
public final class SessionPausedCalls implements PausedCalls {

    static final String PROBLEM = JsonParser.toJson(new ToolResult.Problem<>(
            "O pedido de autorização passou da alçada automática da Aurora e está com um regulador, que ainda não"
                    + " decidiu.",
            "Diga ao segurado que um regulador da Aurora vai decidir. Não diga que o reparo foi autorizado nem"
                    + " recusado."));

    private final SessionService sessions;

    public SessionPausedCalls(SessionService sessions) {
        this.sessions = sessions;
    }

    @Override
    public void waiting(ConversationId conversation, List<AssistantMessage.ToolCall> calls) {
        if (calls.isEmpty()) {
            return;
        }
        sessions.appendEvent(SessionEvent.builder()
                .sessionId(conversation.value())
                .message(ToolResponseMessage.builder()
                        .responses(calls.stream()
                                .map(call -> new ToolResponseMessage.ToolResponse(call.id(), call.name(), PROBLEM))
                                .toList())
                        .build())
                .build());
    }
}
