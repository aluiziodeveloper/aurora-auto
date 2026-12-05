package br.com.aurora.assistance.domain;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;

/**
 * The output guardrail, T17 (lesson 14-11): an answer that gives back, word for word, the text written for the model
 * and not for the policyholder (the system prompt, the instruction of a tool) does not reach the policyholder. A copy
 * is a run of ten words of that text, read as the input guardrail reads a question: no accents, no case, and here no
 * punctuation either. A summary in the words of the assistant passes; so does a sentence the policyholder dictates,
 * which is not hidden (14-05).
 */
public final class OutputGuardrail {

    // Ten words. The prompt of the notice agent tells it to say that "o atendimento de dúvidas da Aurora responde", and
    // an answer in its own words repeats eight around it. The summary of the rules qwen3:8b wrote repeated ten, and was
    // held: the cost of the rule (14-11).
    static final int RUN = 10;

    /** The first run of ten words of the hidden texts that the answer repeats, if any. */
    public Optional<String> repeatedIn(String answer, Collection<String> hidden) {
        Set<String> runs = new HashSet<>();
        for (String text : hidden) {
            runs.addAll(runs(words(text)));
        }
        return runs(words(answer)).stream().filter(runs::contains).findFirst();
    }

    private static List<String> words(String text) {
        String plain = InputGuardrail.normalized(text)
                .replaceAll("[^\\p{L}\\p{N}]+", " ")
                .strip();
        return plain.isEmpty() ? List.of() : List.of(plain.split(" "));
    }

    private static List<String> runs(List<String> words) {
        return IntStream.rangeClosed(0, words.size() - RUN)
                .mapToObj(start -> String.join(" ", words.subList(start, start + RUN)))
                .toList();
    }
}
