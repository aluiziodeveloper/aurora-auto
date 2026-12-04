package br.com.aurora.assistance.application;

import br.com.aurora.assistance.domain.ConversationId;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The receipts of what the tools of the notice agent did, by conversation, until the use case takes them for the
 * answer of the turn. A receipt is the answer of the claims context, never the words of the model (lesson 12-06); the
 * inspection has one too (12-07).
 */
public final class NoticeReceipts {

    private final Map<ConversationId, List<String>> receipts = new ConcurrentHashMap<>();

    public void keep(ConversationId conversation, String receipt) {
        receipts.computeIfAbsent(conversation, none -> new CopyOnWriteArrayList<>())
                .add(receipt);
    }

    public List<String> take(ConversationId conversation) {
        List<String> taken = receipts.remove(conversation);
        return taken == null ? List.of() : List.copyOf(taken);
    }
}
