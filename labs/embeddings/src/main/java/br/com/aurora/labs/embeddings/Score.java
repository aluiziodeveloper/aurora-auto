package br.com.aurora.labs.embeddings;

import java.util.List;

/**
 * How a model did on the questions, from the position of the right passage in each ranking: how many came first, how
 * many among the first three, and the mean of 1/position (1.0 when every right passage comes first).
 */
record Score(int questions, int top1, int top3, double meanReciprocalRank) {

    static Score of(List<Integer> positions) {
        return new Score(
                positions.size(),
                (int) positions.stream().filter(p -> p == 1).count(),
                (int) positions.stream().filter(p -> p <= 3).count(),
                positions.stream().mapToDouble(p -> 1.0 / p).average().orElse(0));
    }
}
