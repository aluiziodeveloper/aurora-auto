package br.com.aurora.labs.embeddings;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import org.junit.jupiter.api.Test;

class RankingTest {

    private final Map<String, float[]> passages = Map.of(
            "far", new float[] {0, 1},
            "close", new float[] {1, 0.1f},
            "middle", new float[] {2, 2});

    @Test
    void putsTheClosestPassageFirst() {
        Ranking ranking = Ranking.of(new float[] {1, 0}, passages);

        assertThat(ranking.passages()).extracting(Ranking.Scored::id).containsExactly("close", "middle", "far");
    }

    @Test
    void tellsThePositionOfAPassage() {
        Ranking ranking = Ranking.of(new float[] {1, 0}, passages);

        assertThat(ranking.positionOf("close")).isEqualTo(1);
        assertThat(ranking.positionOf("far")).isEqualTo(3);
    }

    @Test
    void refusesAPassageThatIsNotThere() {
        Ranking ranking = Ranking.of(new float[] {1, 0}, passages);

        assertThatThrownBy(() -> ranking.positionOf("cg-99"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("no passage cg-99");
    }
}
