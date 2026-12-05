package br.com.aurora.assistance.adapters.springai;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.assistance.application.AgentName;
import br.com.aurora.assistance.domain.ConversationId;
import org.junit.jupiter.api.Test;
import org.springframework.ai.session.DefaultSessionService;
import org.springframework.ai.session.InMemorySessionRepository;
import org.springframework.ai.session.SessionService;

/** Who answers a conversation, kept in its session: a conversation lasts weeks, longer than the JVM (15-05). */
class SessionConversationAgentsTest {

    final SessionService sessions = DefaultSessionService.builder()
            .sessionRepository(InMemorySessionRepository.builder().build())
            .build();

    final SessionConversationAgents agents = new SessionConversationAgents(sessions);

    @Test
    void theLastHandoffIsTheAgentOfTheConversation() {
        ConversationId conversation = ConversationId.newOne();

        agents.handedTo(conversation, AgentName.NOTICE);
        agents.handedTo(conversation, AgentName.ASSISTANT);

        assertThat(agents.of(conversation)).contains(AgentName.ASSISTANT);
        assertThat(agents.of(ConversationId.newOne())).isEmpty();
    }

    // The handoff is an event of the log, of its own type: the view that goes to the model has only messages.
    @Test
    void theHandoffStaysOutOfThePrompt() {
        ConversationId conversation = ConversationId.newOne();

        agents.handedTo(conversation, AgentName.NOTICE);

        assertThat(sessions.getActiveMessages(conversation.value())).isEmpty();
    }
}
