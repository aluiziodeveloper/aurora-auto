package br.com.aurora.labs.embeddings;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;

class SimilarityTest {

    @Test
    void sameDirectionIsOneWhateverTheLength() {
        assertThat(Similarity.cosine(new float[] {3, 4}, new float[] {6, 8})).isCloseTo(1.0, within(1e-9));
    }

    @Test
    void oppositeDirectionIsMinusOne() {
        assertThat(Similarity.cosine(new float[] {1, 0}, new float[] {-2, 0})).isCloseTo(-1.0, within(1e-9));
    }

    @Test
    void perpendicularIsZero() {
        assertThat(Similarity.cosine(new float[] {1, 0}, new float[] {0, 5})).isCloseTo(0.0, within(1e-9));
    }

    @Test
    void vectorsOfDifferentSizesDoNotCompare() {
        // Two embedding models, two sizes: 1,024 numbers for qwen3-embedding, 768 for nomic-embed-text.
        assertThatThrownBy(() -> Similarity.cosine(new float[] {1, 0}, new float[] {1, 0, 0}))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("vectors of different sizes: 2 and 3");
    }

    @Test
    void aVectorOfZerosHasNoDirection() {
        assertThatThrownBy(() -> Similarity.cosine(new float[] {0, 0}, new float[] {1, 0}))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("a vector of zeros has no direction");
    }
}
