package br.com.aurora.claims.adapters.mcp;

import br.com.aurora.claims.application.AuthorizeRepairEstimate;
import br.com.aurora.claims.application.RepairEstimateNotFound;
import br.com.aurora.claims.domain.ClaimStepRefused;
import br.com.aurora.claims.domain.RepairEstimateId;
import java.util.UUID;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;

/**
 * Inbound adapter: the tools of the claims server, with the catalog the assistant measured in module 08, word for word.
 * The tool translates the question to the application of the context and the answer back; the rule is the use case's.
 * Not a @Component: the claims server declares it, and the back office, which scans the beans of the context, does not.
 */
public final class ClaimsTools {

    private final AuthorizeRepairEstimate authorize;

    public ClaimsTools(AuthorizeRepairEstimate authorize) {
        this.authorize = authorize;
    }

    // Unlike the policy tools, this one writes: an authorized estimate does not change again (RN11), so it is
    // destructive, and a second call changes nothing, so it is idempotent. Declared even where the default agrees,
    // because the hint is a choice of the catalog, not of the library (ADR 0009).
    @McpTool(
            name = "authorizeRepair",
            annotations =
                    @McpTool.McpAnnotations(
                            readOnlyHint = false,
                            destructiveHint = true,
                            idempotentHint = true,
                            openWorldHint = false),
            description = "Autoriza o reparo do veículo pelo orçamento que a oficina enviou. Use quando o segurado"
                    + " pedir para autorizar o reparo de um orçamento. Acima da alçada automática da Aurora, um"
                    + " regulador decide antes de a autorização valer. O status é AUTHORIZED (o reparo está"
                    + " autorizado).")
    public ToolResult<RepairAuthorization> authorizeRepair(
            @McpToolParam(
                            description = "Código do orçamento, como está no documento da oficina: 36 caracteres,"
                                    + " com letras, números e hífens. Nunca use um código que o segurado não escreveu")
                    String estimateId) {
        RepairEstimateId id;
        try {
            id = new RepairEstimateId(UUID.fromString(estimateId));
        } catch (IllegalArgumentException malformed) {
            return new ToolResult.Problem<>(
                    estimateId + " não é um código de orçamento: ele tem 36 caracteres, com letras, números e hífens.",
                    "Peça ao segurado para conferir o código no documento da oficina. Não tente outro código.");
        }
        try {
            authorize.authorize(id);
        } catch (RepairEstimateNotFound unknown) {
            return new ToolResult.Problem<>(
                    "Não existe orçamento com o código " + estimateId + ".",
                    "Peça ao segurado para conferir o código no documento da oficina. Não tente outro código.");
        } catch (ClaimStepRefused notOpen) {
            return new ToolResult.Problem<>(
                    "O orçamento " + estimateId + " não está aberto: ele já foi autorizado ou foi substituído.",
                    "Diga ao segurado que este orçamento não pode ser autorizado de novo. Não autorize outro.");
        }
        return new ToolResult.Answer<>(new RepairAuthorization(estimateId, RepairAuthorization.Status.AUTHORIZED));
    }
}
