package br.com.aurora.claims.adapters.jpa;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * The row of a repair estimate (lesson 15-09). JPA fills the fields through the empty constructor, hence the
 * suppression for NullAway.
 */
@Entity
@Table(name = "repair_estimate")
@SuppressWarnings("NullAway.Init")
class RepairEstimateEntity {

    @Id
    UUID id;

    @Column(name = "claim_id")
    UUID claimId;

    String shop;

    BigDecimal amount;

    String status;

    @Nullable
    UUID replaces;

    @Nullable
    @Column(name = "superseded_by")
    UUID supersededBy;

    protected RepairEstimateEntity() {}
}
