package br.com.aurora.inspection.domain;

import br.com.aurora.shared.domain.Money;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * The inspection of a reported claim: scheduled, then completed once, with the damage estimate of the inspector. The
 * claim is a reference by its id: the inspection context does not know the claims domain.
 */
public final class Inspection {

    private final InspectionId id;
    private final UUID claim;
    private final String plate;
    private @Nullable Money damageEstimate;

    private Inspection(InspectionId id, UUID claim, String plate) {
        this.id = id;
        this.claim = claim;
        this.plate = plate;
    }

    public static Inspection schedule(InspectionId id, UUID claim, String plate) {
        return new Inspection(id, claim, plate);
    }

    public void complete(Money damageEstimate) {
        if (this.damageEstimate != null) {
            throw new IllegalStateException("An inspection is completed only once");
        }
        this.damageEstimate = damageEstimate;
    }

    public InspectionId id() {
        return id;
    }

    public UUID claim() {
        return claim;
    }

    public String plate() {
        return plate;
    }

    public Optional<Money> damageEstimate() {
        return Optional.ofNullable(damageEstimate);
    }

    @Override
    public boolean equals(@Nullable Object other) {
        return other instanceof Inspection inspection && id.equals(inspection.id);
    }

    @Override
    public int hashCode() {
        return id.hashCode();
    }
}
