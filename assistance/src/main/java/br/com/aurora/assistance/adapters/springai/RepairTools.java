package br.com.aurora.assistance.adapters.springai;

import br.com.aurora.assistance.application.AuthorizeRepair;
import br.com.aurora.assistance.domain.RepairAuthorization;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

/**
 * Adapter: the authorization of a repair as a tool of the model. No requiresConfirmation here: the confirmation
 * policies only add up, and the annotation would stop every call, also the ones under the limit (lesson 08-09).
 */
public final class RepairTools {

    public static final String AUTHORIZE_REPAIR = "authorizeRepair";

    private final AuthorizeRepair authorizeRepair;

    public RepairTools(AuthorizeRepair authorizeRepair) {
        this.authorizeRepair = authorizeRepair;
    }

    @Tool(
            name = AUTHORIZE_REPAIR,
            description = "Autoriza o reparo do veículo pelo orçamento que a oficina enviou. Use quando o segurado"
                    + " pedir para autorizar o reparo de um orçamento. Acima da alçada automática da Aurora, um"
                    + " regulador decide antes de a autorização valer. O status é AUTHORIZED (o reparo está"
                    + " autorizado).")
    public ToolResult<RepairAuthorization> authorizeRepair(
            @ToolParam(
                            description = "Código do orçamento, como está no documento da oficina: 36 caracteres,"
                                    + " com letras, números e hífens. Nunca use um código que o segurado não escreveu")
                    String estimateId) {
        RepairAuthorization authorization = authorizeRepair.authorize(estimateId);
        return switch (authorization.status()) {
            case AUTHORIZED -> new ToolResult.Answer<>(authorization);
            case NOT_OPEN ->
                new ToolResult.Problem<>(
                        "O orçamento " + estimateId + " não está aberto: ele já foi autorizado ou foi substituído.",
                        "Diga ao segurado que este orçamento não pode ser autorizado de novo. Não autorize outro.");
            case UNKNOWN_ESTIMATE ->
                new ToolResult.Problem<>(
                        "Não existe orçamento com o código " + estimateId + ".",
                        "Peça ao segurado para conferir o código no documento da oficina. Não tente outro código.");
            case INVALID_ESTIMATE_ID ->
                new ToolResult.Problem<>(
                        estimateId + " não é um código de orçamento: ele tem 36 caracteres, com letras, números e"
                                + " hífens.",
                        "Peça ao segurado para conferir o código no documento da oficina. Não tente outro código.");
        };
    }
}
