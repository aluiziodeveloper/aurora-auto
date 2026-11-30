package br.com.aurora.assistance.application;

import br.com.aurora.assistance.domain.Coverage;
import br.com.aurora.assistance.domain.CoverageStatus;
import java.time.LocalDate;

/** Port: what the policy context says about a coverage of a policy on a date. */
public interface PolicyCoverages {

    CoverageStatus statusOf(String policyNumber, Coverage coverage, LocalDate date);
}
