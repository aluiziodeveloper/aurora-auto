package br.com.aurora.assistance.adapters.springai;

import br.com.aurora.assistance.application.CheckCoverage;
import br.com.aurora.assistance.application.ListCoverages;
import br.com.aurora.assistance.domain.CoverageList;
import br.com.aurora.assistance.domain.CoverageStatus;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

/**
 * Adapter: the use cases about coverages as tools of the model, one tool per question of the insured (D50). The tools
 * only translate; the rules are in the use cases.
 */
public final class CoverageTools {

    private static final String POLICY_NUMBER = "Número da apólice, como o segurado escreveu: AUR, o ano com quatro"
            + " dígitos e seis dígitos, separados por hífen. Nunca use um número que o segurado não escreveu";

    private final CheckCoverage checkCoverage;
    private final ListCoverages listCoverages;

    public CoverageTools(CheckCoverage checkCoverage, ListCoverages listCoverages) {
        this.checkCoverage = checkCoverage;
        this.listCoverages = listCoverages;
    }

    // The coverage is an enum: the schema lists the accepted values, and the model cannot send the whole description as
    // the argument, as the first version did (INC-08).
    // The descriptions are the v3-pt of ToolDescriptionsCheck, measured against the first version and an English one
    // (lesson 08-05): when to use each tool, what each status means, and the number with no example to copy.
    @Tool(
            name = "checkCoverage",
            description = "Responde se a apólice do segurado tem hoje uma cobertura específica e, se tiver, a franquia"
                    + " em reais. Use quando o segurado perguntar por uma cobertura; para saber todas, use"
                    + " listCoverages. O status é COVERED (a apólice tem a cobertura), NOT_COVERED (a apólice não"
                    + " inclui essa cobertura) ou OUTSIDE_PERIOD (a apólice não está vigente hoje).")
    public ToolResult<CoverageStatus> checkCoverage(
            @ToolParam(description = POLICY_NUMBER) String policyNumber,
            @ToolParam(
                            description = "Cobertura perguntada: COLLISION (colisão), THEFT (roubo ou furto), FIRE"
                                    + " (incêndio), GLASS (vidros, como o para-brisa), THIRD_PARTY (danos a"
                                    + " terceiros) ou OTHER (qualquer outra, que não está nesta lista)")
                    @Nullable
                    AskedCoverage coverage) {
        if (coverage == null) {
            return new ToolResult.Problem<>(
                    "A chamada veio sem a cobertura.",
                    "Chame checkCoverage de novo com uma das coberturas do esquema; para saber todas, use"
                            + " listCoverages.");
        }
        if (coverage.coverage().isEmpty()) {
            return new ToolResult.Problem<>(
                    "A Aurora não tem essa cobertura na lista: colisão, roubo ou furto, incêndio, vidros e danos a"
                            + " terceiros.",
                    "Não afirme cobertura nem franquia para o que o segurado perguntou. Diga que um atendente da"
                            + " Aurora vai confirmar.");
        }
        CoverageStatus status =
                checkCoverage.check(policyNumber, coverage.coverage().get());
        return switch (status.status()) {
            case INVALID_POLICY_NUMBER -> malformed(policyNumber);
            case UNKNOWN_POLICY -> unknown(policyNumber);
            case COVERED, NOT_COVERED, OUTSIDE_PERIOD -> new ToolResult.Answer<>(status);
        };
    }

    // "Which coverages do I have": one call, and not one call per coverage (lesson 08-04).
    @Tool(
            name = "listCoverages",
            description = "Lista todas as coberturas que a apólice do segurado tem hoje, cada uma com a franquia em"
                    + " reais. Use quando o segurado perguntar quais coberturas tem, ou quais são as franquias. O status"
                    + " é IN_FORCE (a apólice está vigente) ou OUTSIDE_PERIOD (a apólice não está vigente hoje, e não há"
                    + " coberturas).")
    public ToolResult<CoverageList> listCoverages(@ToolParam(description = POLICY_NUMBER) String policyNumber) {
        CoverageList list = listCoverages.list(policyNumber);
        return switch (list.status()) {
            case INVALID_POLICY_NUMBER -> malformed(policyNumber);
            case UNKNOWN_POLICY -> unknown(policyNumber);
            case IN_FORCE, OUTSIDE_PERIOD -> new ToolResult.Answer<>(list);
        };
    }

    // No example number: the model took the example of a description as the number of the insured (lesson 08-05).
    private static <T> ToolResult<T> malformed(String policyNumber) {
        return new ToolResult.Problem<>(
                policyNumber + " não é um número de apólice: ele tem AUR, o ano com quatro dígitos e seis dígitos.",
                "Peça ao segurado para conferir o número da apólice. Não tente outro número.");
    }

    private static <T> ToolResult<T> unknown(String policyNumber) {
        return new ToolResult.Problem<>(
                "Não existe apólice com o número " + policyNumber + ".",
                "Peça ao segurado para conferir o número da apólice. Não afirme cobertura nem franquia.");
    }
}
