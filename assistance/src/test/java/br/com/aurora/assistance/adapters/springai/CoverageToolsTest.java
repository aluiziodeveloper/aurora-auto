package br.com.aurora.assistance.adapters.springai;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.assistance.application.CheckCoverage;
import br.com.aurora.assistance.application.ListCoverages;
import br.com.aurora.assistance.domain.Coverage;
import br.com.aurora.assistance.domain.CoverageList;
import br.com.aurora.assistance.domain.CoverageStatus;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;

class CoverageToolsTest {

    private static final Clock NOV_30 = Clock.fixed(Instant.parse("2026-11-30T12:00:00Z"), ZoneOffset.UTC);

    private final CoverageTools tools = new CoverageTools(
            new CheckCoverage((policy, coverage, date) -> statusOf(policy, coverage), NOV_30),
            new ListCoverages(
                    (policy, date) -> new CoverageList(policy, CoverageList.Status.UNKNOWN_POLICY, List.of()), NOV_30));

    // The policy context, as the adapter translates it: 000123 has collision, 12345 is not a policy number, and any
    // other number is unknown. For the list, every number is unknown.
    private static CoverageStatus statusOf(String policy, Coverage coverage) {
        if (policy.equals("AUR-2026-000123")) {
            return coverage == Coverage.COLLISION
                    ? new CoverageStatus(policy, coverage, CoverageStatus.Status.COVERED, new BigDecimal("2500.00"))
                    : new CoverageStatus(policy, coverage, CoverageStatus.Status.NOT_COVERED, null);
        }
        if (policy.equals("AUR-2026-12345")) {
            return new CoverageStatus(policy, coverage, CoverageStatus.Status.INVALID_POLICY_NUMBER, null);
        }
        return new CoverageStatus(policy, coverage, CoverageStatus.Status.UNKNOWN_POLICY, null);
    }

    @Test
    void anAnswerOfThePolicyComesAsAnAnswer() {
        assertThat(tools.checkCoverage("AUR-2026-000123", AskedCoverage.GLASS))
                .isEqualTo(new ToolResult.Answer<>(new CoverageStatus(
                        "AUR-2026-000123", Coverage.GLASS, CoverageStatus.Status.NOT_COVERED, null)));
    }

    @Test
    void aMalformedNumberComesAsAProblemWithNoNumberToCopy() {
        assertThat(tools.checkCoverage("AUR-2026-12345", AskedCoverage.GLASS))
                .isEqualTo(new ToolResult.Problem<>(
                        "AUR-2026-12345 não é um número de apólice: ele tem AUR, o ano com quatro dígitos e seis"
                                + " dígitos.",
                        "Peça ao segurado para conferir o número da apólice. Não tente outro número."));
    }

    @Test
    void anUnknownPolicyComesAsAProblem() {
        assertThat(tools.checkCoverage("AUR-2026-000456", AskedCoverage.COLLISION))
                .isEqualTo(new ToolResult.Problem<>(
                        "Não existe apólice com o número AUR-2026-000456.",
                        "Peça ao segurado para conferir o número da apólice. Não afirme cobertura nem franquia."));
        assertThat(tools.listCoverages("AUR-2026-000456"))
                .isEqualTo(new ToolResult.Problem<>(
                        "Não existe apólice com o número AUR-2026-000456.",
                        "Peça ao segurado para conferir o número da apólice. Não afirme cobertura nem franquia."));
    }

    // The schema marks the coverage as required, and the model left it out in the three rounds of lesson 08-04.
    @Test
    void aCallWithoutTheCoverageComesAsAProblem() {
        assertThat(tools.checkCoverage("AUR-2025-000789", null))
                .isEqualTo(new ToolResult.Problem<>(
                        "A chamada veio sem a cobertura.",
                        "Chame checkCoverage de novo com uma das coberturas do esquema; para saber todas, use"
                                + " listCoverages."));
    }

    // With only the five coverages in the schema, "does it cover flood?" became FIRE, and the assistant said a policy
    // with fire "covers flood" (lesson 08-06). OTHER gives the model a way to say the question is not in the list.
    @Test
    void aCoverageOutsideTheListComesAsAProblem() {
        assertThat(tools.checkCoverage("AUR-2026-000123", AskedCoverage.OTHER))
                .isEqualTo(new ToolResult.Problem<>(
                        "A Aurora não tem essa cobertura na lista: colisão, roubo ou furto, incêndio, vidros e danos a"
                                + " terceiros.",
                        "Não afirme cobertura nem franquia para o que o segurado perguntou. Diga que um atendente da"
                                + " Aurora vai confirmar."));
    }
}
