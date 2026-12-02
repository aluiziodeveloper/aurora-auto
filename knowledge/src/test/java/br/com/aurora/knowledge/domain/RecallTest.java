package br.com.aurora.knowledge.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class RecallTest {

    private static final PassageRef GLASS = new PassageRef("aurora", "Cláusula 8. Vidros");
    private static final PassageRef DEDUCTIBLE = new PassageRef("aurora", "Cláusula 16. Franquia");
    private static final PassageRef ITEMS = new PassageRef("circular-639", "Art. 9");
    private static final PassageRef OTHER = new PassageRef("circular-621", "Art. 28");

    @Test
    void everyExpectedPassageInTheFirstKIsARecallOfOne() {
        assertThat(Recall.at(4, List.of(OTHER, GLASS, ITEMS), Set.of(GLASS, ITEMS)))
                .isEqualTo(1.0);
    }

    @Test
    void recallCountsTheExpectedPassagesFoundAndNotTheSizeOfK() {
        // Two expected, one in the first four: half of what the question needs reached the model.
        assertThat(Recall.at(4, List.of(GLASS, OTHER, DEDUCTIBLE), Set.of(GLASS, ITEMS)))
                .isEqualTo(0.5);
    }

    @Test
    void aPassageAfterKIsNotFound() {
        assertThat(Recall.at(2, List.of(OTHER, DEDUCTIBLE, GLASS), Set.of(GLASS)))
                .isEqualTo(0.0);
    }

    @Test
    void theFirstHitIsThePositionOfTheFirstExpectedPassage() {
        assertThat(Recall.firstHit(List.of(OTHER, DEDUCTIBLE, GLASS), Set.of(GLASS, ITEMS)))
                .isEqualTo(3);
        assertThat(Recall.firstHit(List.of(OTHER), Set.of(GLASS))).isZero();
    }

    @Test
    void aQuestionWithoutExpectedPassagesMeasuresNothing() {
        assertThatIllegalArgumentException().isThrownBy(() -> Recall.at(4, List.of(GLASS), Set.of()));
    }
}
