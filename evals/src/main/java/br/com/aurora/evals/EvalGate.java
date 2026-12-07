package br.com.aurora.evals;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Whether the scores of an evaluation let a change through. */
public final class EvalGate {

    /**
     * The cases of a family that passed.
     *
     * @param passed the cases that passed
     * @param total the cases of the family
     */
    public record Score(int passed, int total) {}

    /**
     * The decision of the gate.
     *
     * @param passed the change can go on
     * @param failures what held it back
     */
    public record Verdict(boolean passed, List<String> failures) {}

    // The share of each family that must pass, declared with the family. Coverage: the cases come from the domain,
    // and each one has a single right call, so one miss is a regression. Claim status: prompt v8, the one in
    // production, made 4 of 5 (lesson 17-06); the gate holds that line, and a prompt that does worse stops here.
    static final Map<String, Double> THRESHOLDS = Map.of("coverage", 1.0, "claim-status", 0.8);

    private EvalGate() {}

    public static Verdict check(Map<String, Score> scores) {
        List<String> failures = new ArrayList<>();
        // One rate per family: in all, 17 of 20 hides a family that went from 4 of 5 to 2 of 5.
        new TreeMap<>(scores).forEach((family, score) -> {
            Double threshold = THRESHOLDS.get(family);
            if (threshold == null) {
                failures.add(family + " has no threshold");
            } else if ((double) score.passed() / score.total() < threshold) {
                failures.add(family + " " + score.passed() + "/" + score.total() + ", below " + threshold);
            }
        });
        return new Verdict(failures.isEmpty(), List.copyOf(failures));
    }
}
