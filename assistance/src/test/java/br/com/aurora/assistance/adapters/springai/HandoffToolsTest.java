package br.com.aurora.assistance.adapters.springai;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.assistance.application.AgentName;
import br.com.aurora.assistance.application.Handoffs;
import br.com.aurora.assistance.domain.ConversationId;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.advisor.api.MemoryAdvisor;
import org.springframework.ai.chat.model.ToolContext;

/** The tools a model calls to hand the conversation off: they only ask; the use case hands it (lesson 15-05). */
class HandoffToolsTest {

    final Handoffs handoffs = new Handoffs();
    final HandoffTools tools = new HandoffTools(handoffs);
    final ConversationId conversation = ConversationId.newOne();
    final ToolContext context = new ToolContext(Map.of(MemoryAdvisor.CONVERSATION_ID, conversation.value()));

    @Test
    void theNoticeAgentHandsOffToTheAssistant() {
        tools.handOffToAssistant(context);

        assertThat(handoffs.take(conversation)).contains(AgentName.ASSISTANT);
        assertThat(handoffs.take(conversation)).isEmpty();
    }

    @Test
    void theAssistantHandsOffToTheNoticeAgent() {
        tools.handOffToNotice(context);

        assertThat(handoffs.take(conversation)).contains(AgentName.NOTICE);
    }
}
