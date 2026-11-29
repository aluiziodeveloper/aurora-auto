package br.com.aurora.assistance.application;

import br.com.aurora.assistance.domain.Answer;
import br.com.aurora.assistance.domain.Question;
import java.util.Optional;

/** Port: the language model that writes the assistant's answers. */
public interface AssistantModel {

    /**
     * Returns the model's answer, or empty when the model answered with no text.
     *
     * @throws AssistantModelUnavailable when the model could not be reached
     */
    Optional<Answer> answer(Question question);
}
