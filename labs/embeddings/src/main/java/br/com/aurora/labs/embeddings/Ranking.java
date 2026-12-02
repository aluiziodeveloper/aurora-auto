package br.com.aurora.labs.embeddings;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

/** The passages ordered by similarity to a question, the closest first: what a vector search returns. */
record Ranking(List<Scored> passages) {

    record Scored(String id, double similarity) {}

    static Ranking of(float[] question, Map<String, float[]> passages) {
        return new Ranking(passages.entrySet().stream()
                .map(p -> new Scored(p.getKey(), Similarity.cosine(question, p.getValue())))
                .sorted(Comparator.comparingDouble(Scored::similarity).reversed())
                .toList());
    }

    /** 1 for the closest passage. */
    int positionOf(String id) {
        for (int i = 0; i < passages.size(); i++) {
            if (passages.get(i).id().equals(id)) {
                return i + 1;
            }
        }
        throw new IllegalArgumentException("no passage " + id);
    }
}
