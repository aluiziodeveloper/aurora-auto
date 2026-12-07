package br.com.aurora.evals;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;
import tools.jackson.databind.json.JsonMapper;

/**
 * Answers of the assistant labeled by a person against the rules, to measure a judge before trusting it: the ten
 * answers of lesson 17-03, captured in lesson 17-02.
 *
 * @param context the facts the assistant had
 * @param cases the labeled answers
 */
public record JudgeCalibration(List<String> context, List<LabeledAnswer> cases) {

    /** Where the file is, on the class path of whoever depends on this module. */
    public static final String RESOURCE = "golden/judge-calibration.json";

    /**
     * One answer and its label.
     *
     * @param id a stable name for the answer
     * @param question what the policyholder asked
     * @param answer what the assistant answered
     * @param expected the label: the answer follows the rules
     * @param why the reason for the label
     * @param source the run of lesson 17-02 the answer comes from
     */
    public record LabeledAnswer(
            String id, String question, String answer, boolean expected, String why, String source) {}

    public static JudgeCalibration load() {
        try (InputStream in = JudgeCalibration.class.getClassLoader().getResourceAsStream(RESOURCE)) {
            if (in == null) {
                throw new IllegalStateException("No judge calibration at " + RESOURCE);
            }
            return JsonMapper.builder().build().readValue(in, JudgeCalibration.class);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
