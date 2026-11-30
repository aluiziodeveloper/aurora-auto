package br.com.aurora.assistance.domain;

import java.util.UUID;

/**
 * One conversation of a policyholder with the assistant. It may last weeks, from before the notice to the repair, and
 * every question in it is answered with what was said before.
 */
public record ConversationId(String value) {

    public ConversationId {
        if (value.isBlank()) {
            throw new IllegalArgumentException("the conversation id is blank");
        }
    }

    public static ConversationId newOne() {
        return new ConversationId(UUID.randomUUID().toString());
    }
}
