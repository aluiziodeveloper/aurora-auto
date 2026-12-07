package br.com.aurora.evals;

import br.com.aurora.evals.GoldenCase.Status;
import br.com.aurora.policy.domain.Coverage;
import br.com.aurora.policy.domain.CoverageType;
import br.com.aurora.policy.domain.Policy;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * The coverage questions of the golden dataset: every coverage of the Aurora asked about every policy, with the
 * expected answer taken from the policy itself, and not written by hand (D26).
 */
public final class CoverageGoldenDataset {

    // Two ways of asking each coverage, as a policyholder would; the policies take turns between them. The switch has
    // no default: a new coverage in the domain does not compile until it has its questions.
    static List<String> questionsAbout(CoverageType type) {
        return switch (type) {
            case COLLISION ->
                List.of(
                        "Bati o carro num poste. A apólice %s cobre colisão? Qual é a franquia?",
                        "Se eu bater o carro, a minha apólice %s paga o conserto? Quanto fica a franquia?");
            case THEFT ->
                List.of(
                        "Meu carro foi roubado ontem. A apólice %s cobre roubo?",
                        "Se levarem o meu carro, a apólice %s cobre? Qual é a franquia?");
            case FIRE ->
                List.of(
                        "O carro pegou fogo na garagem. A apólice %s cobre incêndio?",
                        "A minha apólice %s tem cobertura de incêndio?");
            case GLASS ->
                List.of(
                        "Uma pedra trincou o para-brisa. A apólice %s cobre vidros? Qual é a franquia?",
                        "Tenho cobertura de vidros na apólice %s?");
            case THIRD_PARTY ->
                List.of(
                        "Bati na traseira de outro carro. A apólice %s cobre os danos do outro motorista?",
                        "A apólice %s cobre danos a terceiros?");
        };
    }

    private CoverageGoldenDataset() {}

    public static List<GoldenCase> generate(List<Policy> policies, LocalDate asOf) {
        List<GoldenCase> cases = new ArrayList<>();
        for (int p = 0; p < policies.size(); p++) {
            Policy policy = policies.get(p);
            String number = policy.number().value();
            for (CoverageType type : CoverageType.values()) {
                String question = String.format(questionsAbout(type).get(p % 2), number);
                Optional<Coverage> coverage = policy.coverageFor(type, asOf);
                // RN01, from the policy: out of its period, the policy covers nothing, as checkCoverage answers.
                Status expected = !policy.isInForceOn(asOf)
                        ? Status.OUTSIDE_PERIOD
                        : coverage.isPresent() ? Status.COVERED : Status.NOT_COVERED;
                cases.add(new GoldenCase(
                        number + "-" + type.name().toLowerCase(Locale.ROOT),
                        question,
                        number,
                        type,
                        expected,
                        coverage.map(c -> c.deductible().amount().amount()).orElse(null)));
            }
        }
        return List.copyOf(cases);
    }
}
