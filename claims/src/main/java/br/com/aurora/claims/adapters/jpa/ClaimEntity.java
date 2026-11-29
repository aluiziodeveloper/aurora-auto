package br.com.aurora.claims.adapters.jpa;

import br.com.aurora.claims.domain.ReviewReason;
import br.com.aurora.claims.domain.VehicleCondition;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * The row of a claim. It is not the domain's {@code Claim}: the adapter maps one to the other, so the domain does not
 * know JPA. JPA fills the fields through the empty constructor, hence the suppression for NullAway.
 */
@Entity
@Table(name = "claim")
@SuppressWarnings("NullAway.Init")
class ClaimEntity {

    @Id
    UUID id;

    @Column(name = "idempotency_key")
    String idempotencyKey;

    @Column(name = "policy_number")
    String policyNumber;

    String plate;

    @Column(name = "event_date")
    LocalDate eventDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "vehicle_condition")
    VehicleCondition vehicleCondition;

    @Column(name = "reported_on")
    LocalDate reportedOn;

    String status;

    @Nullable
    BigDecimal amount;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "claim_review_reason", joinColumns = @JoinColumn(name = "claim_id"))
    @Enumerated(EnumType.STRING)
    @Column(name = "reason")
    Set<ReviewReason> reviewReasons = EnumSet.noneOf(ReviewReason.class);

    protected ClaimEntity() {}
}
