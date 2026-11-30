package br.com.aurora.assistance.application;

import br.com.aurora.assistance.domain.Answer;
import br.com.aurora.assistance.domain.ConversationId;
import br.com.aurora.assistance.domain.Question;
import java.util.function.Consumer;

/** Use case: answers a question of the policyholder, or hands it off to a person. */
public final class AnswerQuestion {

    private final AssistantModel model;

    public AnswerQuestion(AssistantModel model) {
        this.model = model;
    }

    public Answer answer(ConversationId conversation, Question question) {
        try {
            return model.answer(conversation, question).orElse(Answer.HAND_OFF);
        } catch (AssistantModelUnavailable unavailable) {
            return Answer.HAND_OFF;
        }
    }

    /** Answers in parts, for a chat that shows the text as the model writes it. */
    public Answer answer(ConversationId conversation, Question question, Consumer<String> parts) {
        try {
            return model.answer(conversation, question, parts).orElse(Answer.HAND_OFF);
        } catch (AssistantModelUnavailable unavailable) {
            return Answer.HAND_OFF;
        }
    }
}
