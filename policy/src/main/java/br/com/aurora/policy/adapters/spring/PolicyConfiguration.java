package br.com.aurora.policy.adapters.spring;

import br.com.aurora.policy.adapters.memory.InMemoryPolicyRepository;
import br.com.aurora.policy.adapters.memory.InMemoryVehicleValueTable;
import br.com.aurora.policy.application.PolicyQueries;
import br.com.aurora.policy.application.PolicyRepository;
import br.com.aurora.policy.application.VehicleValueTable;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** The policy context as beans. The policies and the Aurora table stay in memory until the policy context gets its own. */
@Configuration(proxyBeanMethods = false)
class PolicyConfiguration {

    @Bean
    InMemoryPolicyRepository policyRepository() {
        return new InMemoryPolicyRepository();
    }

    @Bean
    InMemoryVehicleValueTable vehicleValueTable() {
        return new InMemoryVehicleValueTable();
    }

    @Bean
    PolicyQueries policyQueries(PolicyRepository policies, VehicleValueTable table) {
        return new PolicyQueries(policies, table);
    }
}
