package br.com.aurora.shared.domain;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * RN04: the personal data of a text, out of reach of the model. The CPF, the CNH, the phone and the e-mail become
 * placeholders, with no way back: the model never needs them. The plate becomes a pseudonym, PLACA-1, PLACA-2, and
 * {@link #restore} puts it back in the answer, because the notice needs it. One mask per call to the model; what is
 * stored, as the passages of the index, is {@link #redact redacted}, the plate too.
 */
public final class PersonalDataMask {

    private static final Pattern EMAIL = Pattern.compile("[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+");
    // The CNH has eleven digits, as a CPF without punctuation: it is told apart by its name before it.
    private static final Pattern CNH = Pattern.compile("(?i)(\\bCNH\\D{0,12})\\d{11}(?!\\d)");
    private static final Pattern CPF = Pattern.compile("(?<![\\d.])\\d{3}\\.?\\d{3}\\.?\\d{3}-?\\d{2}(?![\\d])");
    private static final Pattern PHONE =
            Pattern.compile("(?<![\\w-])(\\+55\\s?)?\\(?\\d{2}\\)?\\s?9?\\d{4}[-\\s]?\\d{4}(?![\\w-])");
    // Not followed by a space and a digit: "aur 2026 000123" is a policy number, not the plate AUR2026.
    private static final Pattern PLATE =
            Pattern.compile("(?i)(?<![\\w-])([A-Z]{3})[-\\s]?(\\d[A-Z0-9]\\d{2})(?![\\w-]|\\s\\d)");
    // The model may drop the dash or change the case: PLACA1 and placa-1 are PLACA-1 (lesson 06-10).
    private static final Pattern PSEUDONYM = Pattern.compile("(?i)PLACA-?(\\d+)");

    // The end of a text that may still become a pseudonym with the next part: P, PL, … PLACA-, PLACA-1 (lesson 06-11).
    private static final Pattern PSEUDONYM_START = Pattern.compile("(?i)P(?:L(?:A(?:C(?:A-?\\d*)?)?)?)?$");

    private final Map<String, String> plates = new LinkedHashMap<>();
    private final Map<String, String> pseudonyms = new LinkedHashMap<>();

    public String mask(String text) {
        return PLATE.matcher(withoutContacts(text)).replaceAll(found -> Matcher.quoteReplacement(pseudonymOf(found)));
    }

    /**
     * The personal data of a text that is stored, as the index: no way back for any of it. A stored pseudonym would
     * come back, through {@link #restore}, as the plate of whoever asks next.
     */
    public static String redact(String text) {
        return PLATE.matcher(withoutContacts(text)).replaceAll("[placa]");
    }

    private static String withoutContacts(String text) {
        String masked = EMAIL.matcher(text).replaceAll("[e-mail]");
        masked = CNH.matcher(masked).replaceAll("$1[CNH]");
        masked = CPF.matcher(masked).replaceAll("[CPF]");
        return PHONE.matcher(masked).replaceAll("[telefone]");
    }

    /** The plates back in the model's answer. */
    public String restore(String answer) {
        return PSEUDONYM
                .matcher(answer)
                .replaceAll(found ->
                        Matcher.quoteReplacement(pseudonyms.getOrDefault("PLACA-" + found.group(1), found.group())));
    }

    /** Restores an answer that arrives in parts, as in a stream: a pseudonym may be split across them. */
    public Restoring restoring() {
        return new Restoring();
    }

    /** One streamed answer. Holds back the end of a part while it may still be the start of a pseudonym. */
    public final class Restoring {

        private final StringBuilder held = new StringBuilder();

        private Restoring() {}

        /** The text ready to be shown, restored; may be empty while a pseudonym is being held. */
        public String next(String part) {
            held.append(part);
            Matcher start = PSEUDONYM_START.matcher(held);
            int ready = start.find() ? start.start() : held.length();
            String text = restore(held.substring(0, ready));
            held.delete(0, ready);
            return text;
        }

        /** What was still held when the answer ended. */
        public String rest() {
            String text = restore(held.toString());
            held.setLength(0);
            return text;
        }
    }

    private String pseudonymOf(MatchResult found) {
        String plate = (found.group(1) + found.group(2)).toUpperCase(Locale.ROOT);
        return plates.computeIfAbsent(plate, key -> {
            String pseudonym = "PLACA-" + (plates.size() + 1);
            pseudonyms.put(pseudonym, key);
            return pseudonym;
        });
    }
}
