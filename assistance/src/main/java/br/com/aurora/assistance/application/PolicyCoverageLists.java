package br.com.aurora.assistance.application;

import br.com.aurora.assistance.domain.CoverageList;
import java.time.LocalDate;

/** Port: the coverages the policy context lists for a policy on a date. */
public interface PolicyCoverageLists {

    CoverageList coveragesOf(String policyNumber, LocalDate date);
}
