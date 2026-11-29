package br.com.aurora.assistance.application;

import br.com.aurora.assistance.domain.Answer;
import br.com.aurora.assistance.domain.Question;

/** Use case: answers a question of the policyholder, or hands it off to a person. */
public final class AnswerQuestion {

    private final AssistantModel model;

    public AnswerQuestion(AssistantModel model) {
        this.model = model;
    }

    public Answer answer(Question question) {
        try {
            return model.answer(question).orElse(Answer.HAND_OFF);
        } catch (AssistantModelUnavailable unavailable) {
            return Answer.HAND_OFF;
        }
    }
}
