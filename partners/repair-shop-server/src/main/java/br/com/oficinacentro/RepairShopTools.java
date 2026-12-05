package br.com.oficinacentro;

import br.com.oficinacentro.Yard.EstimateItem;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

/**
 * The tools of Oficina Centro, in the words of the shop: an estimate is a list of items, each with a description and
 * an amount, and the total the shop adds up. The vehicles are in the yard.
 */
@Component
class RepairShopTools {

    record Estimate(
            String estimateNumber,
            String claimNumber,
            String plate,
            List<EstimateItem> items,
            BigDecimal total,
            String status) {}

    record RepairStatus(
            String plate, String status, @Nullable String estimateNumber) {}

    private final Yard yard;
    private final Map<String, Estimate> sent = new ConcurrentHashMap<>();

    RepairShopTools(Yard yard) {
        this.yard = yard;
    }

    @McpTool(
            name = "submitRepairEstimate",
            description = "Envia para a seguradora o orçamento do veículo que está na oficina, para o sinistro dela.")
    Estimate submitRepairEstimate(
            @McpToolParam(description = "Número do sinistro na seguradora") String claimNumber,
            @McpToolParam(description = "Placa do veículo") String plate) {
        List<EstimateItem> items = yard.items(plate)
                .orElseThrow(() -> new IllegalArgumentException("Veículo " + plate + " não está na oficina"));
        return sent.computeIfAbsent(
                plate, p -> new Estimate("OC-" + claimNumber, claimNumber, plate, items, Yard.total(items), "ENVIADO"));
    }

    @McpTool(name = "getRepairStatus", description = "Informa em que etapa está o reparo do veículo.")
    RepairStatus getRepairStatus(@McpToolParam(description = "Placa do veículo") String plate) {
        Estimate estimate = sent.get(plate);
        if (estimate != null) {
            return new RepairStatus(plate, "AGUARDANDO_AUTORIZACAO", estimate.estimateNumber());
        }
        return new RepairStatus(plate, yard.items(plate).isPresent() ? "EM_ORCAMENTO" : "NAO_ESTA_NA_OFICINA", null);
    }
}
