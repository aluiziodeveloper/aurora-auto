package br.com.aurora.assistance.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;

class TokenBudgetTest {

    private final TokenBudget budget = new TokenBudget(60_000);

    @Test
    void allowsAConversationThatHasNotSpentItAll() {
        assertThat(budget.allows(0)).isTrue();
        assertThat(budget.allows(59_999)).isTrue();
    }

    @Test
    void refusesAConversationThatHasSpentItAll() {
        assertThat(budget.allows(60_000)).isFalse();
        assertThat(budget.allows(65_930)).isFalse();
    }

    @Test
    void mustBePositive() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new TokenBudget(0))
                .withMessage("a token budget must be positive");
    }
}
