package br.com.aurora.assistance;

import br.com.aurora.claims.adapters.mcp.ClaimsTools;
import br.com.aurora.claims.adapters.memory.InMemoryRepairEstimateRepository;
import br.com.aurora.claims.application.AuthorizeRepairEstimate;
import br.com.aurora.claims.application.RepairEstimateRepository;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Bean;

/** The application of the claims server that TestAuroraServers starts: the beans of ClaimsServerApplication. */
@EnableAutoConfiguration
class TestClaimsServerApplication {

    @Bean
    RepairEstimateRepository repairEstimateRepository() {
        return new InMemoryRepairEstimateRepository();
    }

    @Bean
    ClaimsTools claimsTools(RepairEstimateRepository estimates) {
        return new ClaimsTools(new AuthorizeRepairEstimate(estimates));
    }
}
