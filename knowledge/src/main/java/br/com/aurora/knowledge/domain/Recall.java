package br.com.aurora.knowledge.domain;

import java.util.List;
import java.util.Set;

/** How well a search finds the passages a question needs (lesson 09-10). */
public final class Recall {

    private Recall() {}

    /**
     * The share of the expected passages among the first k found. Divided by what the question needs, not by k: by k
     * it would be the precision, and a question with one expected passage would never pass 1/k.
     */
    public static double at(int k, List<PassageRef> found, Set<PassageRef> expected) {
        if (expected.isEmpty()) {
            throw new IllegalArgumentException("a question without expected passages measures nothing");
        }
        long hits = found.stream().limit(k).filter(expected::contains).count();
        return (double) hits / expected.size();
    }

    /** The position of the first expected passage found, from 1; 0 when none of them came. */
    public static int firstHit(List<PassageRef> found, Set<PassageRef> expected) {
        for (int i = 0; i < found.size(); i++) {
            if (expected.contains(found.get(i))) {
                return i + 1;
            }
        }
        return 0;
    }
}
