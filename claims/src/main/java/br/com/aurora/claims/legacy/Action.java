package br.com.aurora.claims.legacy;

/** A step the night batch asks the claims service to take. The batch still sends it as text. */
public enum Action {
    INSPECT,
    ESTIMATE,
    DECIDE,
    START_REPAIR,
    FINISH_REPAIR,
    PAY,
    DENY;

    /** The text the batch sends, with the same message the legacy gave for an unknown one. */
    public static Action of(String text) {
        for (Action action : values()) {
            if (text.equals(action.name())) {
                return action;
            }
        }
        throw new IllegalArgumentException("unknown action: " + text);
    }
}
