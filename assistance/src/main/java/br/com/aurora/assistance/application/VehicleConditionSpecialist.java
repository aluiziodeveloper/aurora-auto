package br.com.aurora.assistance.application;

import br.com.aurora.assistance.domain.ClaimCase;
import br.com.aurora.assistance.domain.ClaimPart;
import br.com.aurora.assistance.domain.Finding;
import java.util.List;
import java.util.Map;

/**
 * The specialist of assistance is a rule too: what the insured said about the car in the notice, from which the claims
 * context asked for the tow (lesson 05-04). The Aurora keeps no other assistance of a claim; there is no text for a
 * model to read (lesson 15-04; D112).
 */
public final class VehicleConditionSpecialist implements Specialist {

    @Override
    public ClaimPart part() {
        return ClaimPart.ASSISTANCE;
    }

    @Override
    public Finding analyze(ClaimCase claim, List<Finding> before) {
        String summary = claim.vehicle().equals("NEEDS_TOW")
                ? "O carro não anda: o aviso pediu o guincho."
                : "O carro anda: o aviso não pediu guincho.";
        return new Finding(ClaimPart.ASSISTANCE, Map.of("vehicle", claim.vehicle()), summary);
    }
}
