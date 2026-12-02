package br.com.aurora.knowledge.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class AnswerTest {

    private static final Citation GLASS =
            new Citation("Condições gerais", "2026.1", "Cláusula 8. Vidros", null, null, LocalDate.of(2026, 1, 1));
    private static final Citation DEDUCTIBLE =
            new Citation("Condições gerais", "2026.1", "Cláusula 16. Franquia", null, null, LocalDate.of(2026, 1, 1));
    private static final List<Citation> SOURCES = List.of(GLASS, DEDUCTIBLE);

    @Test
    void anAnswerKeepsTheCitationsItMakesInTheOrderItMakesThem() {
        Answer answer = Answer.of("A franquia de vidros é menor [2]. O para-brisa está coberto [1].", SOURCES);

        assertThat(answer)
                .isEqualTo(new Answer.Cited(
                        "A franquia de vidros é menor [2]. O para-brisa está coberto [1].",
                        List.of(DEDUCTIBLE, GLASS)));
    }

    @Test
    void withoutPassagesThereIsNoAnswer() {
        assertThat(Answer.of("O para-brisa está coberto.", List.of()))
                .isEqualTo(new Answer.NoSource("no passage was found"));
    }

    @Test
    void anAnswerThatCitesNothingIsNoAnswer() {
        assertThat(Answer.of("O para-brisa está coberto.", SOURCES))
                .isEqualTo(new Answer.NoSource("the answer cites no passage"));
    }

    @Test
    void anAnswerThatCitesAPassageItWasNotGivenIsNoAnswer() {
        assertThat(Answer.of("O para-brisa está coberto [1], sem franquia [3].", SOURCES))
                .isEqualTo(new Answer.NoSource("the answer cites [3], and only 2 passages were given"));
    }

    @Test
    void theModelCanSayThePassagesDoNotAnswer() {
        assertThat(Answer.of(" SEM_FONTE\n", SOURCES))
                .isEqualTo(new Answer.NoSource("the model found no answer in the passages"));
    }
}
