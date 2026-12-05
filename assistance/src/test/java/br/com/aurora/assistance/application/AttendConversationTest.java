package br.com.aurora.assistance.application;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.assistance.domain.Answer;
import br.com.aurora.assistance.domain.ConversationId;
import br.com.aurora.assistance.domain.Question;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** The handoff between the agents of a conversation: the model asks for it, the code does it (lesson 15-05; D113). */
class AttendConversationTest {

    final ConversationId conversation = ConversationId.newOne();
    final Handoffs handoffs = new Handoffs();
    final List<String> heard = new ArrayList<>();
    final Map<ConversationId, AgentName> owners = new HashMap<>();

    final ConversationAgents agents = new ConversationAgents() {
        @Override
        public Optional<AgentName> of(ConversationId id) {
            return Optional.ofNullable(owners.get(id));
        }

        @Override
        public void handedTo(ConversationId id, AgentName agent) {
            owners.put(id, agent);
        }
    };

    final Map<ConversationId, UUID> reported = new HashMap<>();

    final ConversationClaims claims = new ConversationClaims() {
        @Override
        public void reported(ConversationId id, UUID claim) {
            reported.put(id, claim);
        }

        @Override
        public Optional<UUID> of(ConversationId id) {
            return Optional.ofNullable(reported.get(id));
        }
    };

    // An agent that answers with its name, and asks for a handoff when the question has the word of the other.
    Agent agent(AgentName name, String handOffOn, AgentName to) {
        return (id, question) -> {
            heard.add(name + ": " + question.text());
            if (question.text().contains(handOffOn)) {
                handoffs.ask(id, to);
            }
            return Answer.fromModel("answered by " + name);
        };
    }

    final AttendConversation attend = new AttendConversation(
            agent(AgentName.NOTICE, "cobre", AgentName.ASSISTANT),
            agent(AgentName.ASSISTANT, "avisar", AgentName.NOTICE),
            (id, question) -> {
                heard.add("ASSISTANT, consulted: " + question.text());
                return Answer.fromModel("answered by ASSISTANT, consulted");
            },
            AgentName.ASSISTANT,
            agents,
            claims,
            handoffs);

    @Test
    void aNewConversationGoesToTheFirstAgent() {
        Answer answer = attend.answer(conversation, new Question("Qual é a franquia?"));

        assertThat(answer.text()).isEqualTo("answered by ASSISTANT");
        assertThat(heard).containsExactly("ASSISTANT: Qual é a franquia?");
    }

    @Test
    void theOtherAgentAnswersInTheSameTurnAndKeepsTheConversation() {
        Answer answer = attend.answer(conversation, new Question("Quero avisar um sinistro."));
        attend.answer(conversation, new Question("A placa é BRA2E19."));

        assertThat(answer.text()).isEqualTo("answered by NOTICE");
        assertThat(heard)
                .containsExactly(
                        "ASSISTANT: Quero avisar um sinistro.",
                        "NOTICE: Quero avisar um sinistro.",
                        "NOTICE: A placa é BRA2E19.");
        assertThat(agents.of(conversation)).contains(AgentName.NOTICE);
    }

    // Two agents that hand the same message back and forth would never answer: one handoff a turn, the second dropped.
    @Test
    void oneHandoffATurn() {
        Answer answer = attend.answer(conversation, new Question("Quero avisar: a apólice cobre guincho?"));
        attend.answer(conversation, new Question("Obrigado."));

        assertThat(answer.text()).isEqualTo("answered by NOTICE");
        assertThat(heard)
                .containsExactly(
                        "ASSISTANT: Quero avisar: a apólice cobre guincho?",
                        "NOTICE: Quero avisar: a apólice cobre guincho?",
                        "NOTICE: Obrigado.");
    }

    // In lesson 15-05, qwen3:8b handed the question to the assistant, and did not hand the plate of the notice back. A
    // question in the middle of a notice is a consultation: the assistant answers the turn, the notice agent keeps the
    // conversation.
    @Test
    void aQuestionInTheMiddleOfANoticeLeavesTheConversationWithTheNoticeAgent() {
        agents.handedTo(conversation, AgentName.NOTICE);

        Answer answer = attend.answer(conversation, new Question("A apólice cobre guincho?"));
        attend.answer(conversation, new Question("A placa é BRA2E19."));

        assertThat(answer.text()).isEqualTo("answered by ASSISTANT, consulted");
        assertThat(heard)
                .containsExactly(
                        "NOTICE: A apólice cobre guincho?",
                        "ASSISTANT, consulted: A apólice cobre guincho?",
                        "NOTICE: A placa é BRA2E19.");
    }

    @Test
    void afterTheNoticeAQuestionTakesTheConversation() {
        agents.handedTo(conversation, AgentName.NOTICE);
        claims.reported(conversation, UUID.fromString("7c1e4b2a-9d3f-4e8a-b5c6-1f2a3b4c5d6e"));

        attend.answer(conversation, new Question("A apólice cobre guincho?"));

        assertThat(agents.of(conversation)).contains(AgentName.ASSISTANT);
    }
}
