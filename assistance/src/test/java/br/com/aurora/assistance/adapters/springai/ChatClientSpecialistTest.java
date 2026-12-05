package br.com.aurora.assistance.adapters.springai;

import static br.com.aurora.assistance.adapters.springai.ScriptedChatModel.text;
import static br.com.aurora.assistance.adapters.springai.ScriptedChatModel.toolCall;
import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.assistance.domain.ClaimCase;
import br.com.aurora.assistance.domain.ClaimPart;
import br.com.aurora.assistance.domain.Finding;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.core.io.ByteArrayResource;

/** A specialist that is an agent: its prompt, only the tools of its part, and the facts kept by the code (15-04). */
class ChatClientSpecialistTest {

    static final ClaimCase INC_15 = new ClaimCase(
            UUID.fromString("00000000-0000-0000-0000-000000000321"),
            "AUR-2026-000321",
            "RIO4F27",
            LocalDate.parse("2026-12-04"),
            "NEEDS_TOW",
            "TotalLoss",
            new BigDecimal("58400.00"),
            Set.of());

    static class PolicyTool {
        @Tool(name = "checkCoverage", description = "Se a apólice tem a cobertura")
        String checkCoverage(String policyNumber, String coverage) {
            return "{\"status\":\"COVERED\",\"deductible\":2500.00}";
        }
    }

    final ScriptedChatModel model = ScriptedChatModel.of(
            toolCall("checkCoverage", "{\"policyNumber\":\"AUR-2026-000321\",\"coverage\":\"COLLISION\"}"),
            text("A apólice cobre colisão, com franquia de R$ 2.500,00."));

    final ChatClientSpecialist coverage = new ChatClientSpecialist(
            ClaimPart.COVERAGE,
            ChatClient.builder(model),
            new ByteArrayResource("Você é o especialista de cobertura.".getBytes()),
            () -> ToolCallbacks.from(new PolicyTool()));

    @Test
    void theFactsAreWhatTheToolsAnsweredAndTheSummaryIsTheModel() {
        Finding finding = coverage.analyze(INC_15, List.of());

        assertThat(finding.part()).isEqualTo(ClaimPart.COVERAGE);
        // The code keeps what the tool answered: the deductible is data, not a number copied from the text (15-02).
        assertThat(finding.facts()).containsEntry("checkCoverage", "{\"status\":\"COVERED\",\"deductible\":2500.00}");
        assertThat(finding.summary()).isEqualTo("A apólice cobre colisão, com franquia de R$ 2.500,00.");
    }

    @Test
    void theModelReadsTheClaimAndWhatTheEarlierPartsFound() {
        coverage.analyze(
                INC_15,
                List.of(new Finding(ClaimPart.INSPECTION, Map.of("inspectionStatus", "COMPLETED"), "concluída")));

        var first = model.prompts().getFirst().getInstructions();
        assertThat(first.getFirst().getMessageType()).isEqualTo(MessageType.SYSTEM);
        assertThat(first.getFirst().getText()).isEqualTo("Você é o especialista de cobertura.");
        assertThat(first.getLast().getText())
                .contains("AUR-2026-000321", "RIO4F27", "2026-12-04", "TotalLoss", "58400.00")
                .contains("INSPECTION: inspectionStatus = COMPLETED");
    }
}
