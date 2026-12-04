package br.com.aurora.assistance;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Bean;

/**
 * The repair shop of the tests: the catalog of Oficina Centro (lesson 11-11), answering with the text a test chooses.
 * The Aurora does not have the code of a partner; it has what the partner sends (lesson 12-03).
 */
@EnableAutoConfiguration
class TestRepairShopApplication {

    /** What the shop answers, by plate, and the plates it was asked. A plate with no answer gets the error of the real shop. */
    static final class Shop {

        final Map<String, String> answers = new ConcurrentHashMap<>();

        final List<String> plates = new CopyOnWriteArrayList<>();

        @McpTool(
                name = "submitRepairEstimate",
                description =
                        "Envia para a seguradora o orçamento do veículo que está na oficina, para o sinistro dela.")
        String submitRepairEstimate(
                @McpToolParam(description = "Número do sinistro na seguradora") String claimNumber,
                @McpToolParam(description = "Placa do veículo") String plate) {
            plates.add(plate);
            String answer = answers.get(plate);
            if (answer == null) {
                throw new IllegalArgumentException("Veículo " + plate + " não está na oficina");
            }
            return answer;
        }

        @McpTool(name = "getRepairStatus", description = "Informa em que etapa está o reparo do veículo.")
        String getRepairStatus(@McpToolParam(description = "Placa do veículo") String plate) {
            return "{\"plate\":\"" + plate + "\",\"status\":\"EM_ORCAMENTO\",\"estimateNumber\":null}";
        }
    }

    @Bean
    Shop shop() {
        return new Shop();
    }
}
