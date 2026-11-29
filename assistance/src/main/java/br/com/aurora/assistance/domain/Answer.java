package br.com.aurora.assistance.domain;

/**
 * What the Aurora answers. An answer the model could not give is handed off to a person: the policyholder is told so,
 * and nothing is made up in its place.
 */
public record Answer(String text, boolean handedOff) {

    public static final Answer HAND_OFF = new Answer(
            "Não consegui responder agora. Um atendente da Aurora vai continuar esta conversa com você.", true);

    public Answer {
        if (text.isBlank()) {
            throw new IllegalArgumentException("the answer is blank");
        }
    }

    public static Answer fromModel(String text) {
        return new Answer(text, false);
    }
}
