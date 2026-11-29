package br.com.aurora.claims.adapters.memory;

import br.com.aurora.claims.application.ClaimRepository;
import br.com.aurora.claims.application.ClaimRepositoryContract;

class InMemoryClaimRepositoryTest extends ClaimRepositoryContract {

    @Override
    protected ClaimRepository repository() {
        return new InMemoryClaimRepository();
    }
}
