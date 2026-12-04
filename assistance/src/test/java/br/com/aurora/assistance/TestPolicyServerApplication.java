package br.com.aurora.assistance;

import br.com.aurora.policy.adapters.mcp.PolicyTools;
import br.com.aurora.policy.adapters.memory.InMemoryPolicyRepository;
import br.com.aurora.policy.adapters.memory.InMemoryVehicleValueTable;
import br.com.aurora.policy.application.PolicyQueries;
import java.time.Clock;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Bean;

/**
 * The application of the policy server that TestPolicyServer starts: what the starters configure, and the two beans the
 * tools need. A class of its own: nested in TestPolicyServer, its beans went to the context of the assistant too.
 */
@EnableAutoConfiguration
class TestPolicyServerApplication {

    @Bean
    InMemoryPolicyRepository policyRepository() {
        return new InMemoryPolicyRepository();
    }

    @Bean
    PolicyTools policyTools(InMemoryPolicyRepository policies) {
        return new PolicyTools(
                new PolicyQueries(policies, new InMemoryVehicleValueTable()), Clock.systemUTC(), policyNumber -> true);
    }
}
