package br.com.aurora.assistance.application;

import br.com.aurora.assistance.domain.Answer;
import br.com.aurora.assistance.domain.ConversationId;
import br.com.aurora.assistance.domain.Question;
import java.util.Optional;

/**
 * Use case: a turn of a conversation, answered by the agent it was handed to (lesson 15-05; D113). A model that reads a
 * message for the other agent asks for a handoff with a tool; the code hands the conversation off, and the other agent
 * answers the same message in the same turn. The answer of the first agent is not shown: the policyholder asked
 * something, and the one who answers it is the other. One handoff a turn: two agents that hand a message back and forth
 * would never answer it. A question in the middle of a notice is a consultation: the assistant, as a consultant,
 * answers the turn, and the notice agent keeps the conversation until the notice is reported (in lesson 15-05,
 * qwen3:8b did not hand the plate of the notice back).
 */
public final class AttendConversation {

    private final Agent notice;
    private final Agent assistant;
    private final Agent consultant;
    private final AgentName first;
    private final ConversationAgents agents;
    private final ConversationClaims claims;
    private final Handoffs handoffs;

    public AttendConversation(
            Agent notice,
            Agent assistant,
            Agent consultant,
            AgentName first,
            ConversationAgents agents,
            ConversationClaims claims,
            Handoffs handoffs) {
        this.notice = notice;
        this.assistant = assistant;
        this.consultant = consultant;
        this.first = first;
        this.agents = agents;
        this.claims = claims;
        this.handoffs = handoffs;
    }

    public Answer answer(ConversationId conversation, Question question) {
        AgentName current = agents.of(conversation).orElse(first);
        Answer answer = agent(current).answer(conversation, question);
        Optional<AgentName> to = handoffs.take(conversation).filter(other -> other != current);
        if (to.isEmpty()) {
            return answer;
        }
        if (aQuestionInTheMiddleOfANotice(conversation, current)) {
            Answer consulted = consultant.answer(conversation, question);
            handoffs.take(conversation);
            return consulted;
        }
        agents.handedTo(conversation, to.get());
        Answer handedOff = agent(to.get()).answer(conversation, question);
        handoffs.take(conversation);
        return handedOff;
    }

    private boolean aQuestionInTheMiddleOfANotice(ConversationId conversation, AgentName current) {
        return current == AgentName.NOTICE && claims.of(conversation).isEmpty();
    }

    private Agent agent(AgentName name) {
        return switch (name) {
            case NOTICE -> notice;
            case ASSISTANT -> assistant;
        };
    }
}
