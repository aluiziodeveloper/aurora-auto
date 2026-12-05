package br.com.aurora.assistance.application;

import br.com.aurora.assistance.domain.Answer;
import br.com.aurora.assistance.domain.ConversationId;
import br.com.aurora.assistance.domain.Question;
import java.util.List;

/**
 * Use case: the policyholder reports a claim talking with the notice agent (lesson 12-06; D80). The conversation is
 * the model's; the receipt is the code's. qwen3:8b said "Aviso de sinistro registrado" with no call to reportClaim:
 * the answer shows the receipt only when the claims context reported the claim in this turn.
 */
public final class ReportClaimByConversation implements Agent {

    private final AnswerQuestion agent;
    private final NoticeReceipts receipts;

    public ReportClaimByConversation(AnswerQuestion agent, NoticeReceipts receipts) {
        this.agent = agent;
        this.receipts = receipts;
    }

    @Override
    public Answer answer(ConversationId conversation, Question message) {
        Answer answer = agent.answer(conversation, message);
        List<String> taken = receipts.take(conversation);
        if (taken.isEmpty()) {
            return answer;
        }
        return new Answer(answer.text() + "\n\n" + String.join("\n\n", taken), answer.handedOff());
    }
}
