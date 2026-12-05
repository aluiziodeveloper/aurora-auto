package br.com.oficinacentro;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** The vehicles in the yard of the shop, each with the items of its estimate: the data of the shop. */
@Component
class Yard {

    record EstimateItem(String description, BigDecimal amount) {}

    // The yard of the shop today: one car, waiting for the estimate.
    private final Map<String, List<EstimateItem>> vehicles = Map.of(
            "BRA2E19",
            List.of(
                    new EstimateItem("Para-choque dianteiro", new BigDecimal("1850.00")),
                    new EstimateItem("Farol esquerdo", new BigDecimal("920.00")),
                    new EstimateItem("Mão de obra de funilaria e pintura", new BigDecimal("2400.00"))));

    Optional<List<EstimateItem>> items(String plate) {
        return Optional.ofNullable(vehicles.get(plate));
    }

    static BigDecimal total(List<EstimateItem> items) {
        return items.stream().map(EstimateItem::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
