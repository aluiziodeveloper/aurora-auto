package br.com.aurora.policy.application;

import br.com.aurora.policy.domain.LicensePlate;
import br.com.aurora.shared.domain.Money;
import java.time.LocalDate;

/** Port: the Aurora table of vehicle values, the base of the reference value (RN09). */
public interface VehicleValueTable {

    Money valueOf(LicensePlate vehicle, LocalDate date);
}
