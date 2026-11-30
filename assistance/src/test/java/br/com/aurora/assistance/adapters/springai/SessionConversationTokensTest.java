package br.com.aurora.assistance.adapters.springai;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.assistance.domain.ConversationId;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.session.DefaultSessionService;
import org.springframework.ai.session.InMemorySessionRepository;
import org.springframework.ai.session.SessionService;

class SessionConversationTokensTest {

    private final SessionService sessions = DefaultSessionService.builder()
            .sessionRepository(InMemorySessionRepository.builder().build())
            .build();

    private final SessionConversationTokens tokens = new SessionConversationTokens(sessions);

    @Test
    void aConversationWithNoSessionHasSpentNothing() {
        assertThat(tokens.spent(ConversationId.newOne())).isZero();
    }

    @Test
    void addsUpWhatEachTurnSpent() {
        ConversationId conversation = ConversationId.newOne();

        tokens.spend(conversation, 1_119);
        tokens.spend(conversation, 2_499);

        assertThat(tokens.spent(conversation)).isEqualTo(3_618);
        assertThat(tokens.spent(ConversationId.newOne())).isZero();
    }

    // The spending is an event of the log, of its own type: the view that goes to the model has only messages.
    @Test
    void theSpendingStaysOutOfThePrompt() {
        ConversationId conversation = ConversationId.newOne();
        tokens.spend(conversation, 1_119);
        sessions.appendMessage(conversation.value(), new UserMessage("Oi, tudo bem?"));

        assertThat(sessions.getActiveMessages(conversation.value()))
                .singleElement()
                .extracting(message -> message.getText())
                .isEqualTo("Oi, tudo bem?");
    }
}
