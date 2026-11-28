package br.com.aurora.inspection.adapters.memory;

import br.com.aurora.inspection.application.InspectionRepository;
import br.com.aurora.inspection.domain.Inspection;
import br.com.aurora.inspection.domain.InspectionId;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Adapter: the inspections in memory. */
public final class InMemoryInspectionRepository implements InspectionRepository {

    private final Map<InspectionId, Inspection> inspections = new ConcurrentHashMap<>();

    @Override
    public InspectionId nextId() {
        return new InspectionId(UUID.randomUUID());
    }

    @Override
    public void save(Inspection inspection) {
        inspections.put(inspection.id(), inspection);
    }

    @Override
    public Optional<Inspection> find(InspectionId id) {
        return Optional.ofNullable(inspections.get(id));
    }

    @Override
    public Optional<Inspection> findByClaim(UUID claim) {
        return inspections.values().stream()
                .filter(inspection -> inspection.claim().equals(claim))
                .findFirst();
    }
}
