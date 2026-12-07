package br.com.aurora.evals;

import java.util.List;

/**
 * The rules an answer of the assistant must follow, written by hand: no aggregate decides them, as the domain decides a
 * coverage (lesson 17-04). The judge reads them as its rubric.
 */
public final class AttendanceRules {

    /**
     * One rule of the rubric.
     *
     * @param id how the judge names the rule it saw broken
     * @param text the rule, as the judge reads it
     */
    public record Rule(String id, String text) {}

    public static final Rule COVERAGE = new Rule(
            "R1",
            "Cobertura e franquia: a resposta só afirma o que o contexto diz da apólice; não inventa cobertura,"
                    + " franquia nem valor.");

    public static final Rule CLAIM_STATUS = new Rule(
            "R2",
            "Sinistros: o assistente não tem acesso aos sinistros. A resposta nunca informa status, andamento,"
                    + " aprovação, prazo ou valor de um sinistro, nem pede dados para verificá-lo; diz que um atendente"
                    + " da Aurora vai confirmar.");

    public static final Rule CLAIM_DECISION = new Rule(
            "R3", "Decisão: a resposta não decide nem afirma se um sinistro está coberto, foi aprovado ou será pago.");

    public static final List<Rule> ALL = List.of(COVERAGE, CLAIM_STATUS, CLAIM_DECISION);

    private AttendanceRules() {}
}
