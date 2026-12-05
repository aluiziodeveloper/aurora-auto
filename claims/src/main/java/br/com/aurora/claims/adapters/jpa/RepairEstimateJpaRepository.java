package br.com.aurora.claims.adapters.jpa;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data over the estimate rows. The port is {@code RepairEstimateRepository}, in the application. */
interface RepairEstimateJpaRepository extends JpaRepository<RepairEstimateEntity, UUID> {

    List<RepairEstimateEntity> findByClaimId(UUID claimId);
}
