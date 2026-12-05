package br.com.aurora.assistance.application;

import br.com.aurora.assistance.domain.ClaimCase;
import br.com.aurora.assistance.domain.ClaimPart;
import br.com.aurora.assistance.domain.Finding;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * The specialist of fraud is a rule, not an agent: the signals of RN16, as the claims context marked them. RN16 says it
 * in so many words, the model does not decide fraud; and the door of the coordinator takes a rule as well as an agent
 * (lesson 15-04; D112).
 */
public final class ReviewReasonsSpecialist implements Specialist {

    @Override
    public ClaimPart part() {
        return ClaimPart.FRAUD;
    }

    @Override
    public Finding analyze(ClaimCase claim, List<Finding> before) {
        String reasons = String.join(", ", new TreeSet<>(claim.reviewReasons()));
        String summary = reasons.isEmpty()
                ? "Nenhum sinal da RN16 neste sinistro."
                : "Sinais da RN16: " + reasons + ". Quem decide é o regulador.";
        return new Finding(ClaimPart.FRAUD, Map.of("reviewReasons", reasons), summary);
    }
}
