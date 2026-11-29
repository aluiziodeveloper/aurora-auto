package br.com.aurora.claims.application;

import java.time.LocalDate;

/** Port: when the coverage of a policy started, from the policy context (RN16). */
public interface CoverageStarts {

    LocalDate coverageStartOf(String policyNumber);
}
