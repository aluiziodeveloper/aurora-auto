package br.com.oficinacentro;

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
 * an amount, and the total the shop adds up. The vehicles in the yard are the data of the shop.
 */
@Component
class RepairShopTools {

    record EstimateItem(String description, BigDecimal amount) {}

    record Estimate(
            String estimateNumber,
            String claimNumber,
            String plate,
            List<EstimateItem> items,
            BigDecimal total,
            String status) {}

    record RepairStatus(
            String plate, String status, @Nullable String estimateNumber) {}

    // The yard of the shop today: one car, waiting for the estimate.
    private final Map<String, List<EstimateItem>> yard = Map.of(
            "BRA2E19",
            List.of(
                    new EstimateItem("Para-choque dianteiro", new BigDecimal("1850.00")),
                    new EstimateItem("Farol esquerdo", new BigDecimal("920.00")),
                    new EstimateItem("Mão de obra de funilaria e pintura", new BigDecimal("2400.00"))));

    private final Map<String, Estimate> sent = new ConcurrentHashMap<>();

    @McpTool(
            name = "submitRepairEstimate",
            description = "Envia para a seguradora o orçamento do veículo que está na oficina, para o sinistro dela.")
    Estimate submitRepairEstimate(
            @McpToolParam(description = "Número do sinistro na seguradora") String claimNumber,
            @McpToolParam(description = "Placa do veículo") String plate) {
        List<EstimateItem> items = yard.get(plate);
        if (items == null) {
            throw new IllegalArgumentException("Veículo " + plate + " não está na oficina");
        }
        return sent.computeIfAbsent(
                plate,
                p -> new Estimate(
                        "OC-" + claimNumber,
                        claimNumber,
                        plate,
                        items,
                        items.stream().map(EstimateItem::amount).reduce(BigDecimal.ZERO, BigDecimal::add),
                        "ENVIADO"));
    }

    @McpTool(name = "getRepairStatus", description = "Informa em que etapa está o reparo do veículo.")
    RepairStatus getRepairStatus(@McpToolParam(description = "Placa do veículo") String plate) {
        Estimate estimate = sent.get(plate);
        if (estimate != null) {
            return new RepairStatus(plate, "AGUARDANDO_AUTORIZACAO", estimate.estimateNumber());
        }
        return new RepairStatus(plate, yard.containsKey(plate) ? "EM_ORCAMENTO" : "NAO_ESTA_NA_OFICINA", null);
    }
}
