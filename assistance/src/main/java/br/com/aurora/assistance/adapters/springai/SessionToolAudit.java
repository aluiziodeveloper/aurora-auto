package br.com.aurora.assistance.adapters.springai;

import br.com.aurora.assistance.domain.ToolInvoked;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.ai.session.CreateSessionRequest;
import org.springframework.ai.session.EventType;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.session.SessionService;
import org.springframework.context.event.EventListener;

/**
 * RN13: each ToolInvoked as an event of its conversation's session, of the type TOOL_INVOKED, as the tokens of RN14
 * (lesson 08-07). The session log is kept in the database of the assistance, and the view that goes to the model takes
 * only the MESSAGE events (lesson 08-11). Outside the conversation, each MCP server of the Aurora keeps who called it,
 * for whom and with which scopes, in its own trail (lesson 16-07).
 */
public final class SessionToolAudit {

    static final EventType TOOL_INVOKED = EventType.of("TOOL_INVOKED");

    private final SessionService sessions;

    public SessionToolAudit(SessionService sessions) {
        this.sessions = sessions;
    }

    @EventListener
    public void on(ToolInvoked event) {
        String session = event.conversation().value();
        sessions.findOrCreate(CreateSessionRequest.builder().id(session).build());
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("tool", event.tool());
        payload.put("toolCallId", event.toolCallId());
        payload.put("arguments", event.arguments());
        payload.put("outcome", event.outcome().name());
        payload.put("result", event.result() == null ? "" : event.result());
        payload.put("scopes", event.scopes());
        payload.put("at", event.at().toString());
        SessionEvent.Builder builder = SessionEvent.builder().sessionId(session).type(TOOL_INVOKED);
        payload.forEach(builder::payload);
        sessions.appendEvent(builder.build());
    }
}
