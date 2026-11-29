package br.com.aurora.claims.adapters.jpa;

import br.com.aurora.claims.application.ClaimRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** The claims repository of the back office: the port over PostgreSQL. */
@Configuration(proxyBeanMethods = false)
class JpaConfiguration {

    @Bean
    ClaimRepository claimRepository(ClaimJpaRepository rows) {
        return new JpaClaimRepository(rows);
    }
}
