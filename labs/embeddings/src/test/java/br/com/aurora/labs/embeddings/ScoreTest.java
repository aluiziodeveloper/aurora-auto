package br.com.aurora.labs.embeddings;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.List;
import org.junit.jupiter.api.Test;

class ScoreTest {

    @Test
    void countsTheQuestionsAnsweredByTheFirstAndByTheFirstThreePassages() {
        Score score = Score.of(List.of(1, 2, 4, 1));

        assertThat(score.questions()).isEqualTo(4);
        assertThat(score.top1()).isEqualTo(2);
        assertThat(score.top3()).isEqualTo(3);
    }

    @Test
    void averagesOneOverThePosition() {
        // (1 + 1/2 + 1/4 + 1) / 4
        assertThat(Score.of(List.of(1, 2, 4, 1)).meanReciprocalRank()).isCloseTo(0.6875, within(1e-9));
    }
}
