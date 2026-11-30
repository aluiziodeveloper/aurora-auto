package br.com.aurora.assistance.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;

class ConversationIdTest {

    @Test
    void eachNewConversationHasItsOwnId() {
        assertThat(ConversationId.newOne()).isNotEqualTo(ConversationId.newOne());
    }

    @Test
    void refusesABlankId() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new ConversationId(" "))
                .withMessage("the conversation id is blank");
    }
}
