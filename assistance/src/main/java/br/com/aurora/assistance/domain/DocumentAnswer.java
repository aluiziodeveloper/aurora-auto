package br.com.aurora.assistance.domain;

import java.util.List;

/**
 * What the documents of the Aurora say about a question of the insured: the text, and where each part of it comes
 * from, as the insured can find it ("Condições gerais, Cláusula 8. Vidros (2026.1, vale a partir de 01/01/2026)").
 */
public record DocumentAnswer(String text, List<String> sources) {

    public DocumentAnswer {
        if (sources.isEmpty()) {
            throw new IllegalArgumentException("an answer of the documents says where it comes from");
        }
        sources = List.copyOf(sources);
    }
}
