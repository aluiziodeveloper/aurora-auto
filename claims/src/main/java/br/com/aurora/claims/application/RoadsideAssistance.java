package br.com.aurora.claims.application;

import br.com.aurora.claims.domain.ClaimId;

/** Port: the 24-hour assistance partner, that sends a tow truck to a car that does not run. */
public interface RoadsideAssistance {

    void dispatchTow(ClaimId claim, String plate);
}
