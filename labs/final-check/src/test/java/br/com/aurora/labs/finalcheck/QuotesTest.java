package br.com.aurora.labs.finalcheck;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** Exercise 3: a hundred partners, each slow, asked at the same time. */
class QuotesTest {

    // A partner that takes 200 ms to answer its price.
    private static Callable<Integer> partner(int price) {
        return () -> {
            Thread.sleep(200);
            return price;
        };
    }

    @Test
    void theQuotesComeInTheOrderOfThePartners() throws Exception {
        assertThat(Quotes.collect(List.of(partner(900), partner(700), partner(800))))
                .containsExactly(900, 700, 800);
    }

    @Test
    void aHundredSlowPartnersTakeAboutAsLongAsOne() throws Exception {
        List<Callable<Integer>> partners =
                IntStream.range(0, 100).mapToObj(QuotesTest::partner).toList();

        long start = System.nanoTime();
        List<Integer> quotes = Quotes.collect(partners);
        Duration elapsed = Duration.ofNanos(System.nanoTime() - start);

        assertThat(quotes).hasSize(100);
        // One after the other would be 20 s.
        assertThat(elapsed).isLessThan(Duration.ofSeconds(2));
    }
}
