package br.com.aurora.assistance.application;

import br.com.aurora.assistance.domain.Answer;
import br.com.aurora.assistance.domain.ConversationId;
import br.com.aurora.assistance.domain.Question;
import java.util.Optional;
import java.util.function.Consumer;

/** Port: the language model that writes the assistant's answers. */
public interface AssistantModel {

    /**
     * Returns the model's answer to a question of the conversation, written with what was said before in it, or empty
     * when the model answered with no text.
     *
     * @throws AssistantModelUnavailable when the model could not be reached
     */
    Optional<Answer> answer(ConversationId conversation, Question question);

    /**
     * Returns the model's answer, passing on each part of its text as it arrives. A model that does not stream gives
     * the whole answer as one part.
     *
     * @throws AssistantModelUnavailable when the model could not be reached
     */
    default Optional<Answer> answer(ConversationId conversation, Question question, Consumer<String> parts) {
        Optional<Answer> answer = answer(conversation, question);
        answer.ifPresent(whole -> parts.accept(whole.text()));
        return answer;
    }
}
