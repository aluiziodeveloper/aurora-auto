package br.com.aurora.assistance;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.assistance.application.AnswerQuestion;
import br.com.aurora.assistance.domain.Answer;
import br.com.aurora.assistance.domain.ConversationId;
import br.com.aurora.assistance.domain.Question;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/** The model out of reach: nothing listens on port 1. The policyholder must hear so in seconds, not minutes. */
@SpringBootTest(properties = "spring.ai.ollama.base-url=http://localhost:1")
class ModelUnavailableIT {

    @Autowired
    AnswerQuestion answerQuestion;

    @Test
    @Timeout(value = 10, unit = TimeUnit.SECONDS)
    void handsOffWithinSecondsWhenTheModelIsOutOfReach() {
        Answer answer = answerQuestion.answer(
                ConversationId.newOne(), new Question("A minha apólice cobre a troca de vidros?"));

        assertThat(answer).isEqualTo(Answer.HAND_OFF);
    }
}
