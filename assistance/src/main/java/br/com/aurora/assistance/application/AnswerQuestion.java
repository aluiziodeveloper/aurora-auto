package br.com.aurora.assistance.application;

import br.com.aurora.assistance.domain.Answer;
import br.com.aurora.assistance.domain.ConversationId;
import br.com.aurora.assistance.domain.Question;
import br.com.aurora.assistance.domain.TokenBudget;
import java.util.function.Consumer;

/**
 * Use case: answers a question of the policyholder, or hands it off to a person. A conversation past its token budget
 * goes to a person without calling the model (RN14, lesson 08-07).
 */
public final class AnswerQuestion {

    private final AssistantModel model;
    private final ConversationTokens tokens;
    private final TokenBudget budget;

    public AnswerQuestion(AssistantModel model, ConversationTokens tokens, TokenBudget budget) {
        this.model = model;
        this.tokens = tokens;
        this.budget = budget;
    }

    public Answer answer(ConversationId conversation, Question question) {
        if (!budget.allows(tokens.spent(conversation))) {
            return Answer.HAND_OFF;
        }
        try {
            return model.answer(conversation, question).orElse(Answer.HAND_OFF);
        } catch (AssistantModelUnavailable unavailable) {
            return Answer.HAND_OFF;
        }
    }

    /** Answers in parts, for a chat that shows the text as the model writes it. */
    public Answer answer(ConversationId conversation, Question question, Consumer<String> parts) {
        if (!budget.allows(tokens.spent(conversation))) {
            return Answer.HAND_OFF;
        }
        try {
            return model.answer(conversation, question, parts).orElse(Answer.HAND_OFF);
        } catch (AssistantModelUnavailable unavailable) {
            return Answer.HAND_OFF;
        }
    }
}
