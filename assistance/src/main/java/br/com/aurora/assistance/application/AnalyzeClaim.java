package br.com.aurora.assistance.application;

import br.com.aurora.assistance.domain.ClaimAnalysis;
import br.com.aurora.assistance.domain.ClaimAnalysis.NextStep;
import br.com.aurora.assistance.domain.ClaimCase;
import br.com.aurora.assistance.domain.ClaimPart;
import br.com.aurora.assistance.domain.Finding;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Use case: the coordinator of the analysis of a claim. The steps and their order are code: each part asked of its
 * specialist, each specialist given what the parts before it found, and the next step decided by a rule. No model
 * chooses what comes next (lesson 15-03; D110).
 */
public final class AnalyzeClaim {

    private final ClaimCases claims;
    // One specialist per part, in the order of the flow: the order of ClaimPart, which an EnumMap keeps.
    private final List<Specialist> specialists;

    public AnalyzeClaim(ClaimCases claims, List<Specialist> specialists) {
        this.claims = claims;
        Map<ClaimPart, Specialist> byPart = new EnumMap<>(ClaimPart.class);
        for (Specialist specialist : specialists) {
            if (byPart.put(specialist.part(), specialist) != null) {
                throw new IllegalArgumentException("two specialists of " + specialist.part());
            }
        }
        for (ClaimPart part : ClaimPart.values()) {
            if (!byPart.containsKey(part)) {
                throw new IllegalArgumentException("no specialist of " + part);
            }
        }
        this.specialists = List.copyOf(byPart.values());
    }

    public ClaimAnalysis analyze(UUID id) {
        ClaimCase claim = claims.find(id).orElseThrow(() -> new UnknownClaim(id));
        List<Finding> findings = new ArrayList<>();
        for (Specialist specialist : specialists) {
            Finding finding = specialist.analyze(claim, List.copyOf(findings));
            if (finding.part() != specialist.part()) {
                throw new IllegalStateException(
                        "the specialist of " + specialist.part() + " answered for " + finding.part());
            }
            findings.add(finding);
        }
        return new ClaimAnalysis(claim, findings, NextStep.of(claim));
    }
}
