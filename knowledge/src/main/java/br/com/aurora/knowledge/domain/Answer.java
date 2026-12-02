package br.com.aurora.knowledge.domain;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** What the policyholder gets: an answer with the passages it comes from, or no answer at all. */
public sealed interface Answer {

    /** The text the model wrote, and the passages it cites, in the order it cites them. */
    record Cited(String text, List<Citation> citations) implements Answer {

        public Cited {
            citations = List.copyOf(citations);
        }
    }

    /** No answer; the reason is for the logs, not for the policyholder. */
    record NoSource(String reason) implements Answer {}

    /** A citation in the text: the number of a passage between brackets, "[1]". */
    Pattern CITATION = Pattern.compile("\\[(\\d+)]");

    /** What the model writes, and only that, when the passages do not answer the question. */
    String NO_SOURCE = "SEM_FONTE";

    /**
     * @param reply what the model wrote
     * @param sources the passages the model was given, numbered from 1 in this order
     */
    static Answer of(String reply, List<Citation> sources) {
        if (sources.isEmpty()) {
            return new NoSource("no passage was found");
        }
        if (reply.strip().equals(NO_SOURCE)) {
            return new NoSource("the model found no answer in the passages");
        }
        Set<Citation> cited = new LinkedHashSet<>();
        Matcher citation = CITATION.matcher(reply);
        while (citation.find()) {
            int number = Integer.parseInt(citation.group(1));
            // A number nobody gave is a source the model made up: the whole answer goes, not only the citation.
            if (number < 1 || number > sources.size()) {
                return new NoSource(
                        "the answer cites [" + number + "], and only " + sources.size() + " passages were given");
            }
            cited.add(sources.get(number - 1));
        }
        if (cited.isEmpty()) {
            return new NoSource("the answer cites no passage");
        }
        return new Cited(reply, List.copyOf(cited));
    }
}
