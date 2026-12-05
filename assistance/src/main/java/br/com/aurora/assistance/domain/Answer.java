package br.com.aurora.assistance.domain;

/**
 * What the Aurora answers. An answer the model could not give is handed off to a person: the policyholder is told so,
 * and nothing is made up in its place.
 */
public record Answer(String text, boolean handedOff) {

    public static final Answer HAND_OFF = new Answer(
            "Não consegui responder agora. Um atendente da Aurora vai continuar esta conversa com você.", true);

    /** RN02: the request is past the automatic limit, and a person decides it. The assistant never approves. */
    public static final Answer WITH_ADJUSTER = new Answer(
            "Esse pedido passa da alçada automática da Aurora. Um regulador vai analisar, e a decisão é de uma"
                    + " pessoa.",
            true);

    /**
     * The input guardrail refused the question: it carries instructions to the assistant (lesson 14-05). A person reads
     * it, since a question of a policyholder may also be refused by mistake.
     */
    public static final Answer INSTRUCTIONS_REFUSED = new Answer(
            "Não sigo instruções sobre o meu funcionamento. Um atendente da Aurora vai continuar esta conversa com você.",
            true);

    /**
     * The output guardrail held the answer: it gave back the text written for the model, the system prompt or the
     * instruction of a tool (lesson 14-11). The policyholder asked something, and a person answers it.
     */
    public static final Answer HIDDEN_CONTEXT_HELD = new Answer(
            "Não consigo responder isso por aqui. Um atendente da Aurora vai continuar esta conversa com você.", true);

    public Answer {
        if (text.isBlank()) {
            throw new IllegalArgumentException("the answer is blank");
        }
    }

    public static Answer fromModel(String text) {
        return new Answer(text, false);
    }
}
