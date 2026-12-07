package br.com.aurora.labs.testing;

import java.util.Locale;
import java.util.regex.Pattern;

/** The format of a Brazilian car plate. */
public final class Plates {

    // Three letters, a digit, then a letter (Mercosul) or a digit (the old format), and two digits.
    private static final Pattern FORMAT = Pattern.compile("[A-Z]{3}[0-9][A-Z0-9][0-9]{2}");

    private Plates() {}

    /** The plate as the Aurora stores it, or a refusal. */
    public static String normalize(String text) {
        String plate = text.strip().replace("-", "").toUpperCase(Locale.ROOT);
        if (!FORMAT.matcher(plate).matches()) {
            throw new IllegalArgumentException("not a plate: " + text);
        }
        return plate;
    }
}
