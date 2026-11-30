package br.com.aurora.assistance.adapters.springai;

import br.com.aurora.assistance.application.CheckCoverage;
import br.com.aurora.assistance.application.ListCoverages;
import br.com.aurora.assistance.domain.Coverage;
import br.com.aurora.assistance.domain.CoverageList;
import br.com.aurora.assistance.domain.CoverageStatus;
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
                    + " inclui essa cobertura), OUTSIDE_PERIOD (a apólice não está vigente hoje) ou UNKNOWN_POLICY (não"
                    + " existe apólice com esse número).")
    public CoverageStatus checkCoverage(
            @ToolParam(description = POLICY_NUMBER) String policyNumber,
            @ToolParam(
                            description = "Cobertura perguntada: COLLISION (colisão), THEFT (roubo ou furto), FIRE"
                                    + " (incêndio), GLASS (vidros, como o para-brisa) ou THIRD_PARTY (danos a"
                                    + " terceiros)")
                    Coverage coverage) {
        return checkCoverage.check(policyNumber, coverage);
    }

    // "Which coverages do I have": one call, and not one call per coverage (lesson 08-04).
    @Tool(
            name = "listCoverages",
            description = "Lista todas as coberturas que a apólice do segurado tem hoje, cada uma com a franquia em"
                    + " reais. Use quando o segurado perguntar quais coberturas tem, ou quais são as franquias. O status"
                    + " é IN_FORCE (a apólice está vigente), OUTSIDE_PERIOD (a apólice não está vigente hoje, e não há"
                    + " coberturas) ou UNKNOWN_POLICY (não existe apólice com esse número).")
    public CoverageList listCoverages(@ToolParam(description = POLICY_NUMBER) String policyNumber) {
        return listCoverages.list(policyNumber);
    }
}
