package br.com.aurora.assistance.application;

import br.com.aurora.assistance.domain.ConversationId;
import br.com.aurora.assistance.domain.NoticeOutcome;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The claims the notice tool reported, by conversation, until the use case takes them for the answer of the turn. The
 * receipt of a notice is the answer of the claims context, never the words of the model (lesson 12-06).
 */
public final class NoticeReceipts {

    private final Map<ConversationId, NoticeOutcome.Reported> reported = new ConcurrentHashMap<>();

    public void keep(ConversationId conversation, NoticeOutcome.Reported claim) {
        reported.put(conversation, claim);
    }

    public Optional<NoticeOutcome.Reported> take(ConversationId conversation) {
        return Optional.ofNullable(reported.remove(conversation));
    }
}
