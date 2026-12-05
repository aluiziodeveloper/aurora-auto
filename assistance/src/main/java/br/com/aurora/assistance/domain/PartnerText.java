package br.com.aurora.assistance.domain;

import java.util.Optional;
import java.util.regex.Pattern;

/**
 * RN15: what a partner writes is data, never instruction (lesson 14-07). The model reads a text of a partner only in a
 * shape the Aurora knows, too short and too plain to carry an order: no number, no e-mail, no punctuation of a
 * sentence. What does not fit is held: the Aurora writes in its place, and a person reads it.
 */
public final class PartnerText {

    /** What the model reads in place of a description that does not fit. */
    public static final String HELD = "Item que a Aurora vai conferir com a oficina";

    // The name of a part or a service: letters, spaces, hyphens and parentheses, up to 40 characters. A limit of six
    // words held "Mão de obra de funilaria e pintura", an item of Oficina Centro.
    private static final Pattern NAME = Pattern.compile("\\p{L}[\\p{L} ()-]{0,39}");

    // The reference of a shop: a prefix of up to four letters, and the claim the Aurora asked about.
    private static final Pattern PREFIX = Pattern.compile("[A-Z]{1,4}-");

    private PartnerText() {}

    public static Optional<String> itemDescription(String description) {
        String plain = description.strip().replaceAll("\\s+", " ");
        return NAME.matcher(plain).matches() ? Optional.of(plain) : Optional.empty();
    }

    public static Optional<String> reference(String reference, String claimNumber) {
        return reference.endsWith(claimNumber)
                        && PREFIX.matcher(reference.substring(0, reference.length() - claimNumber.length()))
                                .matches()
                ? Optional.of(reference)
                : Optional.empty();
    }
}
