package br.com.aurora.assistance.domain;

import java.util.Map;

/**
 * What a specialist found in its part of a claim: the facts as data, which the code reads and hands to the next parts,
 * and the text written next to them. A number that decides never comes from the text (lesson 15-02).
 */
public record Finding(ClaimPart part, Map<String, String> facts, String summary) {

    public Finding {
        facts = Map.copyOf(facts);
    }
}
