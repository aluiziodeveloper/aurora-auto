package br.com.aurora.claimsserver;

import br.com.aurora.claims.adapters.mcp.ClaimsTools;
import br.com.aurora.claims.adapters.memory.InMemoryRepairEstimateRepository;
import br.com.aurora.claims.application.AuthorizeRepairEstimate;
import br.com.aurora.claims.application.RepairEstimateRepository;
import br.com.aurora.mcpsecurity.McpResourceServer;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Profile;

/**
 * The claims server of Aurora: the authorization of a repair over MCP. An application of its own, like the policy
 * server (lesson 11-02). It declares only what its tool needs: the use case and the repair estimates, which live in
 * memory here; the back office keeps them in PostgreSQL since lesson 15-09. It does not scan the configuration of the context, which brings the claims in
 * PostgreSQL, the policy and the inspection.
 */
@SpringBootApplication
@Import(McpResourceServer.class)
public class ClaimsServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(ClaimsServerApplication.class, args);
    }

    @Bean
    RepairEstimateRepository repairEstimateRepository() {
        return new InMemoryRepairEstimateRepository();
    }

    // The annotation scanner of the starter publishes each @McpTool method of the beans. RN12 (lesson 13-09): a tool
    // that writes exists only with the right scope (13-07) and in the right environment, the one started with the
    // profile writes. With no profile, the server has no authorizeRepair: not in the catalog, not to call.
    @Bean
    @Profile("writes")
    ClaimsTools claimsTools(RepairEstimateRepository estimates) {
        return new ClaimsTools(new AuthorizeRepairEstimate(estimates));
    }
}
