package br.com.aurora.claims.adapters.jpa;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data over the claim rows. It is not the port: the port is {@code ClaimRepository}, in the application. */
interface ClaimJpaRepository extends JpaRepository<ClaimEntity, UUID> {

    Optional<ClaimEntity> findByIdempotencyKey(String idempotencyKey);

    List<ClaimEntity> findByPolicyNumber(String policyNumber);
}
