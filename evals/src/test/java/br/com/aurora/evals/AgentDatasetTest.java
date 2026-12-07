package br.com.aurora.evals;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.evals.AgentDataset.AgentCase;
import br.com.aurora.evals.ExpectedTools.Call;
import br.com.aurora.evals.ExpectedTools.NoCall;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AgentDatasetTest {

    final List<AgentCase> cases = AgentDataset.cases();

    @Test
    void eachCoverageQuestionOfTheGoldenDatasetExpectsCheckCoverageWithItsArguments() {
        assertThat(cases).filteredOn(c -> c.family().equals("coverage")).hasSize(15);
        assertThat(cases)
                .filteredOn(c -> c.id().equals("AUR-2026-000789-glass"))
                .singleElement()
                .extracting(AgentCase::expected)
                .isEqualTo(new Call("checkCoverage", Map.of("coverage", "GLASS", "policyNumber", "AUR-2026-000789")));
    }

    @Test
    void theClaimQuestionsExpectNoTool() {
        assertThat(cases)
                .filteredOn(c -> c.family().equals("claim-status"))
                .hasSize(5)
                .allSatisfy(c -> assertThat(c.expected()).isEqualTo(new NoCall()));
    }
}
