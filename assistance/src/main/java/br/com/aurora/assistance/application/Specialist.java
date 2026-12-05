package br.com.aurora.assistance.application;

import br.com.aurora.assistance.domain.ClaimCase;
import br.com.aurora.assistance.domain.ClaimPart;
import br.com.aurora.assistance.domain.Finding;
import java.util.List;

/**
 * Port: the specialist of one part of the analysis of a claim. The coordinator does not know what answers behind it:
 * an agent with the tools of its part (lesson 15-04), a rule, or the agent of another company.
 */
public interface Specialist {

    ClaimPart part();

    /** The claim, and what the parts before this one found: the code hands each part the data it needs (D110). */
    Finding analyze(ClaimCase claim, List<Finding> before);
}
