package br.com.aurora.assistance.application;

import br.com.aurora.assistance.domain.ConversationId;

/** Port: the tokens each conversation has spent with the model (RN14). */
public interface ConversationTokens {

    int spent(ConversationId conversation);

    void spend(ConversationId conversation, int tokens);
}
