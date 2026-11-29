package br.com.aurora.assistance.adapters.springai;

import br.com.aurora.assistance.domain.NoticeDraft;
import br.com.aurora.assistance.domain.Question;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

/**
 * The JSON the model fills in. Spring AI derives its schema from this record, with the patterns and descriptions of
 * {@code @Schema}, and {@code validateSchema()} checks the answer against it. The domain never sees this record.
 */
record ExtractedNotice(
        @Schema(
                nullable = true,
                pattern = POLICY_NUMBER,
                description =
                        "O número da apólice, no formato AUR-2026-000123; nulo se a mensagem não trouxer as letras AUR")
        @Nullable
        String policyNumber,

        @Schema(
                nullable = true,
                pattern = PLATE,
                description = "A placa em maiúsculas, sem espaço nem traço, como BRA2E19")
        @Nullable
        String plate,

        @Schema(nullable = true, description = "A data do evento") @Nullable
        LocalDate eventDate) {

    static final String POLICY_NUMBER = "^AUR-[0-9]{4}-[0-9]{6}$";
    static final String PLATE = "^[A-Z]{3}[0-9][A-Z0-9][0-9]{2}$";

    NoticeDraft toDraft(Question message) {
        String said = lettersAndDigits(message.text());
        return new NoticeDraft(kept(policyNumber, POLICY_NUMBER, said), kept(plate, PLATE, said), eventDate);
    }

    // A field is kept only when it fits its pattern and was in the message. validateSchema() asks again, but after
    // the last attempt it hands over whatever came; and the model completed a policy number nobody wrote in full
    // (lesson 06-08). Anything else, "" included (lesson 06-07), is a field the assistant has to ask for: null.
    private static @Nullable String kept(@Nullable String field, String pattern, String said) {
        return field != null && field.matches(pattern) && said.contains(lettersAndDigits(field)) ? field : null;
    }

    // "aur 2026 000123" and "AUR-2026-000123" are the same number written two ways.
    private static String lettersAndDigits(String text) {
        return text.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
    }
}
