package br.com.aurora.evals;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/**
 * The approved file is what the domain generates today, as the golden master of lesson 04-04: a change in a rule or in
 * a policy of the evaluations fails here until a person looks at the received file and approves it.
 */
class GoldenDatasetTest {

    private static final Path APPROVED = Path.of("src/main/resources/golden/coverage.json");
    private static final Path RECEIVED = Path.of("target/golden/coverage.received.json");

    @Test
    void theApprovedFileIsWhatTheDomainGenerates() throws IOException {
        String received = GoldenDataset.coverage().toJson();
        Files.createDirectories(RECEIVED.getParent());
        Files.writeString(RECEIVED, received);

        assertThat(APPROVED)
                .as("approve with: cp evals/%s evals/%s", RECEIVED, APPROVED)
                .exists();
        assertThat(Files.readString(APPROVED))
                .as("approve with: cp evals/%s evals/%s", RECEIVED, APPROVED)
                .isEqualTo(received);
    }

    @Test
    void theApprovedFileReadsBackAsTheDataset() {
        assertThat(GoldenDataset.approved()).isEqualTo(GoldenDataset.coverage());
    }
}
