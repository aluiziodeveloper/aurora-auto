package br.com.aurora.assistance.adapters.springai;

import br.com.aurora.assistance.application.RepairShop;
import br.com.aurora.assistance.domain.ShopEstimate;
import br.com.aurora.shared.domain.PersonalDataMask;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

/**
 * Adapter: the estimate of a partner shop as a tool of the Aurora (lesson 12-03). The name, the description and the
 * schema are the Aurora's; the shop is behind the port, and its catalog never reaches the model (RN15).
 */
public final class RepairShopTools {

    private final RepairShop shop;

    public RepairShopTools(RepairShop shop) {
        this.shop = shop;
    }

    @Tool(
            name = "requestShopEstimate",
            description = "Pede à oficina credenciada o orçamento do veículo de um sinistro. Devolve os itens, o valor"
                    + " de cada um e o total que a oficina informou. Use quando o segurado perguntar pelo orçamento"
                    + " da oficina. O orçamento da oficina não autoriza nada: quem autoriza o reparo é a Aurora.")
    public ToolResult<ShopEstimate> requestShopEstimate(
            @ToolParam(description = "O número do sinistro, como o segurado escreveu") String claimNumber,
            @ToolParam(description = "A placa do veículo, como o segurado escreveu") String plate,
            ToolContext context) {
        // RN04: the model wrote the pseudonym it read; the shop gets the plate the policyholder wrote.
        String written = context.getContext().get(MaskingAdvisor.MASK) instanceof PersonalDataMask mask
                ? mask.restore(plate)
                : plate;
        return shop.estimate(claimNumber, written)
                .<ToolResult<ShopEstimate>>map(ToolResult.Answer::new)
                .orElseGet(() -> new ToolResult.Problem<>(
                        "A oficina não enviou o orçamento desse veículo.",
                        "Não chame de novo. Diga ao segurado que um atendente da Aurora vai confirmar com a oficina."));
    }
}
