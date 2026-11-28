package br.com.aurora.inspection.application;

import br.com.aurora.inspection.domain.Inspection;
import br.com.aurora.inspection.domain.InspectionId;
import java.util.Optional;
import java.util.UUID;

/** Port: where the inspections are kept. */
public interface InspectionRepository {

    InspectionId nextId();

    void save(Inspection inspection);

    Optional<Inspection> find(InspectionId id);

    Optional<Inspection> findByClaim(UUID claim);
}
