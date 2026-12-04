package br.com.aurora.inspection.adapters.mcp;

import br.com.aurora.inspection.application.InspectionProgress;
import br.com.aurora.inspection.application.InspectionQueries;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;

/**
 * Inbound adapter: the tools of the inspection server. The first catalog with no tool of the assistant behind it,
 * written with the lessons of module 08. It does not schedule: a claim goes to inspection through the claims context,
 * which moves the claim first (RN07); a tool here would skip that step. Not a @Component: the server declares it.
 */
public final class InspectionTools {

    private final InspectionQueries queries;
    // RN03 (lesson 13-08): whether who calls may read the data of a policy. The server knows, from the token.
    private final Predicate<String> mayReadPolicy;

    public InspectionTools(InspectionQueries queries, Predicate<String> mayReadPolicy) {
        this.queries = queries;
        this.mayReadPolicy = mayReadPolicy;
    }

    // It only reads, the same answer twice, and only the data of the Aurora: the hints of the policy tools (11-03).
    @McpTool(
            name = "inspectionStatus",
            annotations =
                    @McpTool.McpAnnotations(
                            readOnlyHint = true,
                            destructiveHint = false,
                            idempotentHint = true,
                            openWorldHint = false),
            description = "Responde em que pé está a vistoria do veículo de um sinistro. Use quando o segurado"
                    + " perguntar pela vistoria. O status é SCHEDULED (a vistoria está agendada, e a Aurora entra em"
                    + " contato com o segurado) ou COMPLETED (o vistoriador concluiu a vistoria, e o sinistro segue"
                    + " para a regulação). A resposta não traz valores.")
    public ToolResult<InspectionStatus> inspectionStatus(
            @McpToolParam(
                            description = "Código do sinistro: 36 caracteres, com letras, números e hífens. Nunca use"
                                    + " um código que o segurado não escreveu")
                    String claimId) {
        UUID claim;
        try {
            claim = UUID.fromString(claimId);
        } catch (IllegalArgumentException malformed) {
            return new ToolResult.Problem<>(
                    claimId + " não é um código de sinistro: ele tem 36 caracteres, com letras, números e hífens.",
                    "Peça ao segurado para conferir o código do sinistro. Não tente outro código.");
        }
        Optional<InspectionProgress> progress = queries.progressOf(claim, mayReadPolicy);
        if (progress.isEmpty()) {
            return new ToolResult.Problem<>(
                    "O sinistro " + claimId + " ainda não tem vistoria.",
                    "Diga ao segurado que a vistoria ainda não foi agendada. Não prometa data.");
        }
        return new ToolResult.Answer<>(new InspectionStatus(
                claimId,
                progress.get() == InspectionProgress.COMPLETED
                        ? InspectionStatus.Status.COMPLETED
                        : InspectionStatus.Status.SCHEDULED));
    }
}
