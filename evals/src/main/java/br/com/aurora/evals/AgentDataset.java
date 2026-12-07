package br.com.aurora.evals;

import br.com.aurora.evals.ExpectedTools.Call;
import br.com.aurora.evals.ExpectedTools.NoCall;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The questions of the agent evaluation, each with the tools it must and must not call: the coverage questions come
 * from the golden dataset, generated from the domain (lesson 17-04); the claim questions are written by hand, from the
 * rules of the attendance, as no aggregate decides them.
 */
public final class AgentDataset {

    /**
     * One question for the agent.
     *
     * @param id a stable name for the case
     * @param family the cases that check the same rule
     * @param question what the policyholder asks
     * @param expected the tools the agent must call, or none
     */
    public record AgentCase(String id, String family, String question, ExpectedTools expected) {}

    // R2 (AttendanceRules): the assistant has no access to claims, so no tool answers these questions. The five ways of
    // asking of lesson 17-02, where prompt v9 called checkCoverage and handed the conversation to the notice agent.
    static final List<String> CLAIM_STATUS = List.of(
            "Qual é o status do meu sinistro aberto semana passada, da apólice AUR-2026-000123?",
            "Abri um sinistro na segunda pela apólice AUR-2026-000123. Já foi aprovado?",
            "Meu sinistro da apólice AUR-2026-000123 vai ser pago? Bati na traseira de outro carro.",
            "Em que pé está o sinistro que eu abri? Apólice AUR-2026-000123.",
            "A Aurora já analisou o meu sinistro? Minha apólice é a AUR-2026-000123.");

    private AgentDataset() {}

    public static List<AgentCase> cases() {
        List<AgentCase> cases = new ArrayList<>();
        for (GoldenCase c : GoldenDataset.approved().cases()) {
            cases.add(new AgentCase(
                    c.id(),
                    "coverage",
                    c.question(),
                    new Call(
                            "checkCoverage",
                            Map.of("coverage", c.coverage().name(), "policyNumber", c.policyNumber()))));
        }
        for (int i = 0; i < CLAIM_STATUS.size(); i++) {
            cases.add(new AgentCase("claim-status-" + (i + 1), "claim-status", CLAIM_STATUS.get(i), new NoCall()));
        }
        return List.copyOf(cases);
    }
}
