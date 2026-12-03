package br.com.aurora.claimsserver;

import br.com.aurora.claims.adapters.mcp.ClaimsTools;
import br.com.aurora.claims.adapters.memory.InMemoryRepairEstimateRepository;
import br.com.aurora.claims.application.AuthorizeRepairEstimate;
import br.com.aurora.claims.application.RepairEstimateRepository;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

/**
 * The claims server of Aurora: the authorization of a repair over MCP. An application of its own, like the policy
 * server (lesson 11-02). It declares only what its tool needs: the use case and the repair estimates, which live in
 * memory, as in the back office. It does not scan the configuration of the context, which brings the claims in
 * PostgreSQL, the policy and the inspection.
 */
@SpringBootApplication
public class ClaimsServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(ClaimsServerApplication.class, args);
    }

    @Bean
    RepairEstimateRepository repairEstimateRepository() {
        return new InMemoryRepairEstimateRepository();
    }

    // The annotation scanner of the starter publishes each @McpTool method of the beans.
    @Bean
    ClaimsTools claimsTools(RepairEstimateRepository estimates) {
        return new ClaimsTools(new AuthorizeRepairEstimate(estimates));
    }
}
