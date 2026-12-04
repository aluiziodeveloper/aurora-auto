package br.com.aurora.assistance.application;

import br.com.aurora.assistance.domain.ConversationId;
import java.util.Optional;
import java.util.UUID;

/**
 * Port: the claim a conversation reported. RF03: the conversation goes on for weeks, so the claim outlives the
 * application; the model never writes its number (lesson 12-07).
 */
public interface ConversationClaims {

    void reported(ConversationId conversation, UUID claim);

    Optional<UUID> of(ConversationId conversation);
}
