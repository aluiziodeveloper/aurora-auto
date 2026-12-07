package br.com.aurora.evals;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.util.List;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * The golden dataset as a file: the day and the cases. It is generated from the domain, approved by a person in the
 * pull request, and read by whoever runs the evaluation.
 *
 * @param asOf the day of the statuses
 * @param cases the questions and what must be true in each answer
 */
public record GoldenDataset(LocalDate asOf, List<GoldenCase> cases) {

    /** Where the approved file is, on the class path of whoever depends on this module. */
    public static final String RESOURCE = "golden/coverage.json";

    private static final JsonMapper JSON =
            JsonMapper.builder().enable(SerializationFeature.INDENT_OUTPUT).build();

    /** The coverage questions of the policies of the evaluations, on the day of the dataset. */
    public static GoldenDataset coverage() {
        return new GoldenDataset(
                EvalPolicies.AS_OF, CoverageGoldenDataset.generate(EvalPolicies.ALL, EvalPolicies.AS_OF));
    }

    /** The approved file. */
    public static GoldenDataset approved() {
        try (InputStream in = GoldenDataset.class.getClassLoader().getResourceAsStream(RESOURCE)) {
            if (in == null) {
                throw new IllegalStateException("No approved golden dataset at " + RESOURCE);
            }
            return JSON.readValue(in, GoldenDataset.class);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public String toJson() {
        return JSON.writeValueAsString(this) + "\n";
    }
}
