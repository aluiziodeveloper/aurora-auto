package br.com.aurora.assistance.adapters.springai;

import static br.com.aurora.assistance.adapters.springai.ScriptedChatModel.text;
import static br.com.aurora.assistance.adapters.springai.ScriptedChatModel.toolCall;
import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.assistance.domain.ConversationId;
import br.com.aurora.assistance.domain.Question;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.session.CreateSessionRequest;
import org.springframework.ai.session.DefaultSessionService;
import org.springframework.ai.session.InMemorySessionRepository;
import org.springframework.ai.session.SessionService;
import org.springframework.ai.session.advisor.SessionAdvisors;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.core.io.ClassPathResource;

/**
 * In lesson 15-05, with the question twice in the session, the notice agent asked again for the policy. A consultation
 * does not keep the question again: the turn of the notice agent kept it. The tool call and its result stay: the session
 * advisor of the turn keeps them, and the memory filter does not reach them.
 */
class ConsultationMemoryTest {

    static class PolicyTool {
        @Tool(name = "checkCoverage", description = "Se a apólice tem a cobertura")
        String checkCoverage(String policyNumber, String coverage) {
            return "{\"status\":\"NOT_COVERED\"}";
        }
    }

    final SessionService sessions = DefaultSessionService.builder()
            .sessionRepository(InMemorySessionRepository.builder().build())
            .build();

    final ConversationId conversation = ConversationId.newOne();

    final ScriptedChatModel model = ScriptedChatModel.of(
            toolCall("checkCoverage", "{\"policyNumber\":\"AUR-2026-000123\",\"coverage\":\"OTHER\"}"),
            text("Um atendente da Aurora vai confirmar."));

    final ChatClientAssistantModel assistant = new ChatClientAssistantModel(
            ChatClient.builder(model).defaultToolCallbacks(ToolCallbacks.from(new PolicyTool())),
            new SystemPrompt(
                    new ClassPathResource("prompts/assistant-system-v8.st"),
                    Clock.fixed(Instant.parse("2026-12-05T15:00:00Z"), ZoneOffset.UTC)),
            SessionAdvisors.builder(sessions).sessionIdInToolContext(true));

    @Test
    void aConsultationDoesNotKeepTheQuestionAgain() {
        sessions.findOrCreate(
                CreateSessionRequest.builder().id(conversation.value()).build());
        sessions.appendMessage(conversation.value(), new UserMessage("A apólice cobre guincho?"));

        assistant.consultation().answer(conversation, new Question("A apólice cobre guincho?"));

        assertThat(sessions.getMessages(conversation.value()))
                .extracting(Message::getText)
                .containsExactly("A apólice cobre guincho?", "", "", "Um atendente da Aurora vai confirmar.");
    }

    @Test
    void theConversationKeepsTheWholeTurn() {
        assistant.answer(conversation, new Question("A apólice cobre guincho?"));

        assertThat(sessions.getMessages(conversation.value())).hasSize(4);
    }
}
