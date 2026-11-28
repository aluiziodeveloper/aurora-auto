package br.com.aurora.policy.adapters.memory;

import br.com.aurora.policy.application.VehicleValueTable;
import br.com.aurora.policy.domain.LicensePlate;
import br.com.aurora.shared.domain.Money;
import java.time.LocalDate;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Adapter: the Aurora table in memory, one value per vehicle, the same on every date. */
public final class InMemoryVehicleValueTable implements VehicleValueTable {

    private final Map<LicensePlate, Money> values = new ConcurrentHashMap<>();

    public void put(LicensePlate vehicle, Money value) {
        values.put(vehicle, value);
    }

    @Override
    public Money valueOf(LicensePlate vehicle, LocalDate date) {
        Money value = values.get(vehicle);
        if (value == null) {
            throw new IllegalArgumentException("No table value for the vehicle " + vehicle);
        }
        return value;
    }
}
