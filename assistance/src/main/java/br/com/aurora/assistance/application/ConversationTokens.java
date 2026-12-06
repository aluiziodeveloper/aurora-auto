package br.com.aurora.assistance.application;

import br.com.aurora.assistance.domain.ConversationId;
import br.com.aurora.assistance.domain.TokenUsage;

/** Port: the tokens each conversation has spent with the model (RN14). */
public interface ConversationTokens {

    int spent(ConversationId conversation);

    void spend(ConversationId conversation, int tokens);

    /** What a turn spent, what went in and what came out apart (lesson 16-08). Counts as its total for the budget. */
    default void spend(ConversationId conversation, TokenUsage turn) {
        spend(conversation, turn.total());
    }
}
