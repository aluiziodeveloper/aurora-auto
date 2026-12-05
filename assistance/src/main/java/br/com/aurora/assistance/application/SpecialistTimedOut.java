package br.com.aurora.assistance.application;

import br.com.aurora.assistance.domain.ClaimPart;
import java.time.Duration;

/** A specialist that did not answer within the time of the analysis: the analysis stops (lesson 15-06). */
public final class SpecialistTimedOut extends RuntimeException {

    public SpecialistTimedOut(ClaimPart part, Duration timeout) {
        super("the specialist of " + part + " did not answer in " + timeout);
    }
}
