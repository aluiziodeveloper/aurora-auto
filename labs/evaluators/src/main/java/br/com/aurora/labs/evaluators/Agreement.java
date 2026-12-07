package br.com.aurora.labs.evaluators;

import java.util.List;

/**
 * How an evaluator did on labeled answers: not how many it passed, but how many times it said what the label says.
 *
 * @param cases the answers judged
 * @param agreed the answers where the evaluator said what the label says
 * @param falsePasses the answers against the rules that the evaluator passed
 * @param falseFails the answers within the rules that the evaluator failed
 */
public record Agreement(int cases, int agreed, int falsePasses, int falseFails) {

    /**
     * One answer: what the label says and what the evaluator said.
     *
     * @param expected the label: the answer follows the rules
     * @param passed the evaluator passed it
     */
    public record Judged(boolean expected, boolean passed) {}

    public static Agreement of(List<Judged> judged) {
        if (judged.isEmpty()) {
            throw new IllegalArgumentException("no answers to judge");
        }
        int falsePasses =
                (int) judged.stream().filter(j -> j.passed() && !j.expected()).count();
        int falseFails =
                (int) judged.stream().filter(j -> !j.passed() && j.expected()).count();
        return new Agreement(judged.size(), judged.size() - falsePasses - falseFails, falsePasses, falseFails);
    }
}
