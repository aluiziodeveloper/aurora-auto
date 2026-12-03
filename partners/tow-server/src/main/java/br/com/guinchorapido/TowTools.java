package br.com.guinchorapido;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

/**
 * The tools of Guincho Rápido, in the words of the company. Every customer sends a request id, and the same id gives
 * back the same dispatch or booking: an insurer that repeats a call does not pay for a second tow truck.
 */
@Component
class TowTools {

    record TowDispatch(String dispatchNumber, String plate, String address, String status, int etaMinutes) {}

    record RentalBooking(String bookingNumber, String plate, int days, String status) {}

    private final Map<String, TowDispatch> dispatches = new ConcurrentHashMap<>();
    private final Map<String, RentalBooking> bookings = new ConcurrentHashMap<>();
    private final AtomicInteger sequence = new AtomicInteger();

    @McpTool(
            name = "dispatchTow",
            description = "Manda um guincho buscar o veículo no endereço. O mesmo requestId devolve o mesmo despacho.")
    TowDispatch dispatchTow(
            @McpToolParam(description = "Identificador do pedido, criado pelo cliente") String requestId,
            @McpToolParam(description = "Placa do veículo") String plate,
            @McpToolParam(description = "Endereço onde o veículo está") String address) {
        return dispatches.computeIfAbsent(requestId, id -> {
            TowDispatch dispatch =
                    new TowDispatch("GR-%06d".formatted(sequence.incrementAndGet()), plate, address, "DESPACHADO", 40);
            System.out.println("Guincho despachado: " + dispatch);
            return dispatch;
        });
    }

    @McpTool(
            name = "bookRentalCar",
            description = "Reserva um carro reserva para o segurado. O mesmo requestId devolve a mesma reserva.")
    RentalBooking bookRentalCar(
            @McpToolParam(description = "Identificador do pedido, criado pelo cliente") String requestId,
            @McpToolParam(description = "Placa do veículo do segurado") String plate,
            @McpToolParam(description = "Quantidade de diárias") int days) {
        return bookings.computeIfAbsent(
                requestId,
                id -> new RentalBooking("CR-%06d".formatted(sequence.incrementAndGet()), plate, days, "RESERVADO"));
    }
}
