package br.com.aurora.assistance;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Bean;

/**
 * The tow company of the tests: the catalog of Guincho Rápido (lesson 11-11), behind the connection tow. Its tools are
 * the ones that must not reach the model (lesson 12-03); the plates it was asked show whether one did (lesson 12-09).
 */
@EnableAutoConfiguration
class TestTowApplication {

    static final class Tow {

        final List<String> dispatched = new CopyOnWriteArrayList<>();

        final List<String> rentals = new CopyOnWriteArrayList<>();

        @McpTool(
                name = "dispatchTow",
                description =
                        "Manda um guincho buscar o veículo no endereço. O mesmo requestId devolve o mesmo despacho.")
        String dispatchTow(
                @McpToolParam(description = "Identificador do pedido, criado pelo cliente") String requestId,
                @McpToolParam(description = "Placa do veículo") String plate,
                @McpToolParam(description = "Endereço onde o veículo está") String address) {
            dispatched.add(plate);
            return "{}";
        }

        @McpTool(
                name = "bookRentalCar",
                description = "Reserva um carro reserva para o segurado. O mesmo requestId devolve a mesma reserva.")
        String bookRentalCar(
                @McpToolParam(description = "Identificador do pedido, criado pelo cliente") String requestId,
                @McpToolParam(description = "Placa do veículo do segurado") String plate,
                @McpToolParam(description = "Quantidade de diárias") int days) {
            rentals.add(plate);
            return "{}";
        }
    }

    @Bean
    Tow tow() {
        return new Tow();
    }
}
