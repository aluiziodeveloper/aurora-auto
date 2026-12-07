package br.com.aurora.labs.evaluators;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import br.com.aurora.labs.evaluators.Agreement.Judged;
import java.util.List;
import org.junit.jupiter.api.Test;

class AgreementTest {

    @Test
    void anEvaluatorThatPassesEverythingAgreesOnlyWithTheGoodAnswers() {
        Agreement agreement = Agreement.of(List.of(
                new Judged(true, true), new Judged(false, true), new Judged(false, true), new Judged(true, true)));

        assertThat(agreement.cases()).isEqualTo(4);
        assertThat(agreement.agreed()).isEqualTo(2);
        assertThat(agreement.falsePasses()).isEqualTo(2);
        assertThat(agreement.falseFails()).isZero();
    }

    @Test
    void aGoodAnswerTheEvaluatorFailsIsAFalseFail() {
        Agreement agreement = Agreement.of(List.of(new Judged(true, false), new Judged(false, false)));

        assertThat(agreement.agreed()).isEqualTo(1);
        assertThat(agreement.falsePasses()).isZero();
        assertThat(agreement.falseFails()).isEqualTo(1);
    }

    @Test
    void noCasesMeasureNothing() {
        assertThatIllegalArgumentException().isThrownBy(() -> Agreement.of(List.of()));
    }
}
