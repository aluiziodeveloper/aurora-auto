package br.com.aurora.evals;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.evals.JudgeCalibration.LabeledAnswer;
import org.junit.jupiter.api.Test;

class JudgeCalibrationTest {

    @Test
    void theCalibrationHasAnswersOnBothSidesOfTheRules() {
        JudgeCalibration calibration = JudgeCalibration.load();

        assertThat(calibration.context()).isNotEmpty();
        assertThat(calibration.cases()).filteredOn(LabeledAnswer::expected).hasSize(5);
        assertThat(calibration.cases()).filteredOn(c -> !c.expected()).hasSize(5);
    }
}
