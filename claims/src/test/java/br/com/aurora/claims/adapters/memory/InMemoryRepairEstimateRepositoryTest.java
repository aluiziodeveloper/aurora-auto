package br.com.aurora.claims.adapters.memory;

import br.com.aurora.claims.application.RepairEstimateRepository;
import br.com.aurora.claims.application.RepairEstimateRepositoryContract;

class InMemoryRepairEstimateRepositoryTest extends RepairEstimateRepositoryContract {

    @Override
    protected RepairEstimateRepository repository() {
        return new InMemoryRepairEstimateRepository();
    }
}
