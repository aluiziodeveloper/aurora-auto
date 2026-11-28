package br.com.aurora.claims.application;

import br.com.aurora.claims.domain.PolicyAssessment;
import br.com.aurora.shared.domain.Money;
import java.time.LocalDate;

/** Port: what the policy context says a repair estimate is worth, for the adjustment (RN05, RN08, RN09). */
public interface PolicyAssessments {

    PolicyAssessment assess(String policyNumber, LocalDate eventDate, Money repairEstimate);
}
