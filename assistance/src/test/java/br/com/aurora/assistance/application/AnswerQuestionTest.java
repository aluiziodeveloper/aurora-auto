package br.com.aurora.assistance.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import br.com.aurora.assistance.domain.Answer;
import br.com.aurora.assistance.domain.Question;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class AnswerQuestionTest {

    private static final Question QUESTION = new Question("A minha apólice cobre a troca de vidros?");

    @Test
    void passesOnTheModelAnswer() {
        AnswerQuestion answerQuestion = new AnswerQuestion(question -> Optional.of(Answer.fromModel("Vou consultar.")));

        Answer answer = answerQuestion.answer(QUESTION);

        assertThat(answer.text()).isEqualTo("Vou consultar.");
        assertThat(answer.handedOff()).isFalse();
    }

    @Test
    void handsOffWhenTheModelGivesNoAnswer() {
        AnswerQuestion answerQuestion = new AnswerQuestion(question -> Optional.empty());

        Answer answer = answerQuestion.answer(QUESTION);

        assertThat(answer).isEqualTo(Answer.HAND_OFF);
        assertThat(answer.handedOff()).isTrue();
    }

    @Test
    void handsOffWhenTheModelIsUnavailable() {
        AnswerQuestion answerQuestion = new AnswerQuestion(question -> {
            throw new AssistantModelUnavailable(new IllegalStateException("connection refused"));
        });

        assertThat(answerQuestion.answer(QUESTION)).isEqualTo(Answer.HAND_OFF);
    }

    @Test
    void aModelThatDoesNotStreamGivesTheWholeAnswerAsOnePart() {
        AnswerQuestion answerQuestion = new AnswerQuestion(question -> Optional.of(Answer.fromModel("Vou consultar.")));
        List<String> parts = new ArrayList<>();

        Answer answer = answerQuestion.answer(QUESTION, parts::add);

        assertThat(parts).containsExactly("Vou consultar.");
        assertThat(answer.text()).isEqualTo("Vou consultar.");
    }

    @Test
    void handsOffWhenTheStreamingModelIsUnavailable() {
        AnswerQuestion answerQuestion = new AnswerQuestion(question -> {
            throw new AssistantModelUnavailable(new IllegalStateException("connection refused"));
        });

        assertThat(answerQuestion.answer(QUESTION, part -> {})).isEqualTo(Answer.HAND_OFF);
    }

    @Test
    void refusesABlankQuestion() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new Question("  "))
                .withMessage("the question is blank");
    }
}
