package br.com.aurora.assistance.adapters.springai;

import br.com.aurora.assistance.application.AuthorizeRepair;
import br.com.aurora.assistance.domain.ConversationId;
import br.com.aurora.assistance.domain.RepairAuthorization;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.EventType;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.session.SessionService;
import org.springframework.ai.util.json.JsonParser;

/**
 * RN02 (lesson 15-09): each call to authorizeRepair that waits for an adjuster becomes a request in the claims context,
 * where the estimate waits, saved, and the adjuster decides it. The conversation does not resume a turn: before the
 * next one, the decision goes into the session as the answer of authorizeRepair, once, and the model reads it as data.
 * In the check, a model that only had the history said the decision was not taken yet, after it was.
 */
public final class AdjusterRequests implements PausedCalls {

    static final EventType ADJUSTER_DECISION = EventType.of("ADJUSTER_DECISION");

    private static final EventFilter AUDIT = EventFilter.builder()
            .eventTypes(Set.of(SessionToolAudit.TOOL_INVOKED, ADJUSTER_DECISION))
            .build();

    private final AuthorizeRepair authorizeRepair;
    private final SessionService sessions;

    public AdjusterRequests(AuthorizeRepair authorizeRepair, SessionService sessions) {
        this.authorizeRepair = authorizeRepair;
        this.sessions = sessions;
    }

    // The arguments of authorizeRepair, as the model wrote them; the policy already read them (lesson 08-10).
    record Arguments(@Nullable String estimateId) {}

    @Override
    public void waiting(ConversationId conversation, List<AssistantMessage.ToolCall> calls) {
        calls.stream()
                .filter(call -> RepairTools.AUTHORIZE_REPAIR.equals(call.name()))
                .map(call -> estimateOf(call.arguments()))
                .filter(estimate -> estimate != null)
                .forEach(authorizeRepair::requestAdjuster);
    }

    // The calls that waited, from the audit of the session (lesson 08-11), less the ones already decided.
    @Override
    public void beforeTurn(ConversationId conversation) {
        String session = conversation.value();
        if (sessions.findById(session) == null) {
            return;
        }
        List<SessionEvent> events = sessions.getEvents(session, AUDIT);
        Set<Object> decided = events.stream()
                .filter(event -> event.getType().equals(ADJUSTER_DECISION))
                .map(event -> event.getPayload().get("toolCallId"))
                .collect(Collectors.toSet());
        events.stream()
                .filter(event -> event.getType().equals(SessionToolAudit.TOOL_INVOKED))
                .filter(event ->
                        RepairTools.AUTHORIZE_REPAIR.equals(event.getPayload().get("tool")))
                .filter(event ->
                        "AWAITING_CONFIRMATION".equals(event.getPayload().get("outcome")))
                .filter(event -> !decided.contains(event.getPayload().get("toolCallId")))
                .forEach(event -> {
                    String estimate =
                            estimateOf(String.valueOf(event.getPayload().get("arguments")));
                    if (estimate != null && authorizeRepair.adjusterAuthorized(estimate)) {
                        decide(session, String.valueOf(event.getPayload().get("toolCallId")), estimate);
                    }
                });
    }

    // The answer authorizeRepair gives for an authorized estimate, as a call of the Aurora's own, after the paused one.
    private void decide(String session, String toolCallId, String estimate) {
        String arguments = JsonParser.toJson(new Arguments(estimate));
        String id = "adjuster-" + toolCallId;
        sessions.appendEvent(SessionEvent.builder()
                .sessionId(session)
                .message(AssistantMessage.builder()
                        .content("")
                        .toolCalls(List.of(
                                new AssistantMessage.ToolCall(id, "function", RepairTools.AUTHORIZE_REPAIR, arguments)))
                        .build())
                .build());
        sessions.appendEvent(SessionEvent.builder()
                .sessionId(session)
                .message(ToolResponseMessage.builder()
                        .responses(List.of(new ToolResponseMessage.ToolResponse(
                                id,
                                RepairTools.AUTHORIZE_REPAIR,
                                JsonParser.toJson(new ToolResult.Answer<>(
                                        new RepairAuthorization(estimate, RepairAuthorization.Status.AUTHORIZED))))))
                        .build())
                .build());
        sessions.appendEvent(SessionEvent.builder()
                .sessionId(session)
                .type(ADJUSTER_DECISION)
                .payload("toolCallId", toolCallId)
                .payload("estimateId", estimate)
                .build());
    }

    private static @Nullable String estimateOf(String json) {
        try {
            Arguments arguments = JsonParser.fromJson(json, Arguments.class);
            return arguments == null ? null : arguments.estimateId();
        } catch (RuntimeException malformed) {
            return null;
        }
    }
}
