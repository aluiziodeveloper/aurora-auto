package br.com.aurora.assistance.adapters.springai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

class SystemPromptTest {

    // 02:00 in UTC is still the evening before in Brasília.
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-29T02:00:00Z"), ZoneOffset.UTC);

    private static SystemPrompt prompt(String version) {
        return new SystemPrompt(new ClassPathResource("prompts/assistant-system-" + version + ".st"), CLOCK);
    }

    @Test
    void v1IsThePromptOfInc06() {
        assertThat(prompt("v1").render())
                .isEqualTo("Você é o assistente virtual da Aurora Auto Seguros. Atenda os segurados com simpatia "
                        + "e responda de forma direta e objetiva, em no máximo três frases.");
    }

    @Test
    void v2TellsTheDateInBrasilia() {
        assertThat(prompt("v2").render()).contains("Hoje é 28/11/2026.");
    }

    @Test
    void v2SaysTheModelHasNoPolicyData() {
        assertThat(prompt("v2").render())
                .contains("Você não tem acesso aos dados de nenhuma apólice nem de nenhum sinistro.")
                .contains("nunca afirme que uma apólice cobre ou não cobre algo");
    }

    @Test
    void v2LeavesNoVariableBehind() {
        assertThat(prompt("v2").render()).doesNotContain("{", "}");
    }

    // v2 and the rules of INC-06, and the search in the conversation (lesson 07-04).
    @Test
    void v3KeepsV2AndNamesTheSearchTool() {
        assertThat(prompt("v3").render())
                .startsWith(prompt("v2").render().strip())
                .contains("procure com a ferramenta conversation_search")
                .doesNotContain("{", "}");
    }

    // The policy through checkCoverage (lesson 08-03): the coverage is no longer forbidden, it comes from the tool.
    @Test
    void v4AsksThePolicyThroughCheckCoverage() {
        assertThat(prompt("v4").render())
                .contains("consulte a ferramenta checkCoverage")
                .doesNotContain("nunca afirme que uma apólice cobre ou não cobre algo")
                .contains("nunca informe valor de indenização, prazo ou status de sinistro")
                .contains("procure com a ferramenta conversation_search")
                .doesNotContain("{", "}");
    }

    @Test
    void v5LeavesTheChoiceOfTheToolToTheDescriptions() {
        assertThat(prompt("v5").render())
                .contains("consulte as ferramentas da apólice")
                .doesNotContain("checkCoverage", "listCoverages")
                .contains("nunca informe valor de indenização, prazo ou status de sinistro")
                .contains("procure com a ferramenta conversation_search")
                .doesNotContain("{", "}");
    }

    @Test
    void v6TellsTheModelToFollowTheInstructionOfAProblemInItsOwnWords() {
        assertThat(prompt("v6").render())
                .contains("Quando uma ferramenta devolver problem e instruction, siga a instruction")
                .contains("com as suas palavras")
                .doesNotContain("checkCoverage", "listCoverages")
                .contains("procure com a ferramenta conversation_search")
                .doesNotContain("{", "}");
    }

    @Test
    void aMissingPromptFailsAtStartup() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> prompt("v9"))
                .withMessage("no prompt at class path resource [prompts/assistant-system-v9.st]");
    }
}
