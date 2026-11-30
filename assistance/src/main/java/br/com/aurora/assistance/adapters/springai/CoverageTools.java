package br.com.aurora.assistance.adapters.springai;

import br.com.aurora.assistance.application.CheckCoverage;
import br.com.aurora.assistance.domain.Coverage;
import br.com.aurora.assistance.domain.CoverageStatus;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

/** Adapter: the CheckCoverage use case as a tool of the model. The tool only translates; the rule is in the use case. */
public final class CoverageTools {

    private final CheckCoverage checkCoverage;

    public CoverageTools(CheckCoverage checkCoverage) {
        this.checkCoverage = checkCoverage;
    }

    // The coverage is an enum: the schema lists the accepted values, and the model cannot send the whole description as
    // the argument, as the first version did (INC-08).
    @Tool(
            name = "checkCoverage",
            description = "Consulta se a apólice do segurado tem hoje uma cobertura e, se tiver, a franquia em reais.")
    public CoverageStatus checkCoverage(
            @ToolParam(description = "Número da apólice, no formato AUR-AAAA-NNNNNN") String policyNumber,
            @ToolParam(description = "Cobertura consultada") Coverage coverage) {
        return checkCoverage.check(policyNumber, coverage);
    }
}
