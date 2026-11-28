package br.com.aurora.claims.application;

import br.com.aurora.claims.domain.PolicyCover;
import java.time.LocalDate;

/** Port: what the policy context says about the event of a notice (RN01). */
public interface PolicyGateway {

    PolicyCover coverFor(String policyNumber, String plate, LocalDate eventDate);
}
