package br.com.aurora.assistance.adapters.springai;

import br.com.aurora.assistance.application.ShopEstimates;
import br.com.aurora.assistance.domain.ShopQuote;
import br.com.aurora.shared.domain.PersonalDataMask;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

/**
 * Adapter: the estimate of a partner shop as a tool of the Aurora (lesson 12-03). The name, the description and the
 * schema are the Aurora's; the shop is behind the port, and its catalog never reaches the model (RN15). Above the
 * inspection, the code asks the agent of the shop for a revision before the model reads the estimate (lesson 15-13).
 */
public final class RepairShopTools {

    private final ShopEstimates estimates;

    public RepairShopTools(ShopEstimates estimates) {
        this.estimates = estimates;
    }

    @Tool(
            name = "requestShopEstimate",
            description = "Pede à oficina credenciada o orçamento do veículo de um sinistro. Devolve os itens, o valor"
                    + " de cada um e o total somado pela Aurora. Se o orçamento passou da estimativa da vistoria, a"
                    + " Aurora já pediu a revisão à oficina, e negotiation diz o resultado: WITHIN_INSPECTION, a"
                    + " oficina revisou até a vistoria; ABOVE_INSPECTION, a melhor oferta ainda passa da vistoria e"
                    + " quem decide é o regulador; NO_ANSWER, a oficina não respondeu agora. Use quando o segurado"
                    + " perguntar pelo orçamento da oficina. O orçamento da oficina não autoriza nada: quem autoriza o"
                    + " reparo é a Aurora.")
    public ToolResult<ShopQuote> requestShopEstimate(
            @ToolParam(description = "O número do sinistro, como o segurado escreveu") String claimNumber,
            @ToolParam(description = "A placa do veículo, como o segurado escreveu") String plate,
            ToolContext context) {
        // RN04: the model wrote the pseudonym it read; the shop gets the plate the policyholder wrote.
        String written = context.getContext().get(MaskingAdvisor.MASK) instanceof PersonalDataMask mask
                ? mask.restore(plate)
                : plate;
        return estimates
                .quote(ToolConversations.of(context), claimNumber, written)
                .<ToolResult<ShopQuote>>map(ToolResult.Answer::new)
                .orElseGet(() -> new ToolResult.Problem<>(
                        "A oficina não enviou o orçamento desse veículo.",
                        "Não chame de novo. Diga ao segurado que um atendente da Aurora vai confirmar com a oficina."));
    }
}
