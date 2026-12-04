package br.com.aurora.assistance.application;

import br.com.aurora.assistance.domain.Answer;
import br.com.aurora.assistance.domain.ConversationId;
import br.com.aurora.assistance.domain.NoticeOutcome;
import br.com.aurora.assistance.domain.Question;

/**
 * Use case: the policyholder reports a claim talking with the notice agent (lesson 12-06; D80). The conversation is
 * the model's; the receipt is the code's. qwen3:8b said "Aviso de sinistro registrado" with no call to reportClaim:
 * the answer shows the receipt only when the claims context reported the claim in this turn.
 */
public final class ReportClaimByConversation {

    private final AnswerQuestion agent;
    private final NoticeReceipts receipts;

    public ReportClaimByConversation(AnswerQuestion agent, NoticeReceipts receipts) {
        this.agent = agent;
        this.receipts = receipts;
    }

    public Answer answer(ConversationId conversation, Question message) {
        Answer answer = agent.answer(conversation, message);
        return receipts.take(conversation)
                .map(claim -> new Answer(answer.text() + "\n\n" + receiptOf(claim), answer.handedOff()))
                .orElse(answer);
    }

    private static String receiptOf(NoticeOutcome.Reported claim) {
        return "Aviso registrado. Número do sinistro: " + claim.claim() + "."
                + (claim.towRequested() ? " A Aurora pediu o guincho." : "");
    }
}
