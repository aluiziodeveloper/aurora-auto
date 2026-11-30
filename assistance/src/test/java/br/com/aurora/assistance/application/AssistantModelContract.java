package br.com.aurora.assistance.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertTimeout;

import br.com.aurora.assistance.domain.Answer;
import br.com.aurora.assistance.domain.ConversationId;
import br.com.aurora.assistance.domain.Question;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * What every {@link AssistantModel} promises, in one suite: the scripted model runs it in the build, each real
 * provider outside of it. The text of the answer is never checked, only its shape: a real model writes a different
 * one. The time is the tolerance each provider declares.
 */
public abstract class AssistantModelContract {

    private static final Question QUESTION = new Question("A minha apólice cobre a troca de vidros?");

    /** A model that answers. */
    protected abstract AssistantModel model();

    /** The same model, out of reach. */
    protected abstract AssistantModel unreachable();

    /** How long one answer may take. */
    protected abstract Duration patience();

    @Test
    void answersAQuestionWithText() {
        Optional<Answer> answer = assertTimeout(patience(), () -> model().answer(ConversationId.newOne(), QUESTION));

        assertThat(answer).hasValueSatisfying(text -> assertThat(text.text()).isNotBlank());
        assertThat(answer.orElseThrow().handedOff()).isFalse();
    }

    @Test
    void theStreamedPartsMakeTheWholeAnswer() {
        List<String> parts = new ArrayList<>();

        Optional<Answer> answer =
                assertTimeout(patience(), () -> model().answer(ConversationId.newOne(), QUESTION, parts::add));

        assertThat(parts).isNotEmpty();
        assertThat(answer).map(Answer::text).contains(String.join("", parts));
    }

    @Test
    void aModelOutOfReachIsUnavailable() {
        assertThatThrownBy(() -> unreachable().answer(ConversationId.newOne(), QUESTION))
                .isInstanceOf(AssistantModelUnavailable.class);
    }

    @Test
    void aModelOutOfReachIsUnavailableWhenStreamingToo() {
        assertThatThrownBy(() -> unreachable().answer(ConversationId.newOne(), QUESTION, part -> {}))
                .isInstanceOf(AssistantModelUnavailable.class);
    }
}
