package br.com.aurora.labs.virtualthreads;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class QuotesTest {

    @Test
    void theAnswersComeInTheOrderThePartnersWereAsked() throws Exception {
        List<Callable<Integer>> partners =
                List.of(answerAfter(300, 1_200), answerAfter(100, 900), answerAfter(200, 1_050));

        assertThat(Quotes.askAll(partners)).containsExactly(1_200, 900, 1_050);
    }

    @Test
    void aThousandPartnersThatTakeOneSecondEachTakeAboutOneSecondInAll() throws Exception {
        List<Callable<Integer>> partners =
                IntStream.range(0, 1_000).mapToObj(i -> answerAfter(1_000, i)).toList();

        long start = System.nanoTime();
        List<Integer> answers = Quotes.askAll(partners);
        Duration took = Duration.ofNanos(System.nanoTime() - start);

        assertThat(answers).hasSize(1_000);
        assertThat(took).isLessThan(Duration.ofSeconds(3));
    }

    @Test
    void eachPartnerIsAskedFromAVirtualThread() throws Exception {
        List<Callable<Boolean>> partners = List.of(
                () -> Thread.currentThread().isVirtual(),
                () -> Thread.currentThread().isVirtual());

        assertThat(Quotes.askAll(partners)).containsOnly(true);
    }

    @Test
    void aPartnerThatFailsIsNamedByItsPosition() {
        List<Callable<Integer>> partners = List.of(answerAfter(10, 1_000), () -> {
            throw new IllegalArgumentException("plate not found");
        });

        assertThatIllegalStateException()
                .isThrownBy(() -> Quotes.askAll(partners))
                .withMessage("partner 2 failed: plate not found");
    }

    private static Callable<Integer> answerAfter(long millis, int amount) {
        return () -> {
            Thread.sleep(millis);
            return amount;
        };
    }
}
