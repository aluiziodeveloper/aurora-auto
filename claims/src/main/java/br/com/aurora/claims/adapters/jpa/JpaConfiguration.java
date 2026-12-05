package br.com.aurora.claims.adapters.jpa;

import br.com.aurora.claims.application.ClaimRepository;
import br.com.aurora.claims.application.RepairEstimateRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** The repositories of the back office: the ports over PostgreSQL. The estimates since lesson 15-09. */
@Configuration(proxyBeanMethods = false)
class JpaConfiguration {

    @Bean
    ClaimRepository claimRepository(ClaimJpaRepository rows) {
        return new JpaClaimRepository(rows);
    }

    @Bean
    RepairEstimateRepository repairEstimateRepository(RepairEstimateJpaRepository rows) {
        return new JpaRepairEstimateRepository(rows);
    }
}
