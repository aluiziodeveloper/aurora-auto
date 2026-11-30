package br.com.aurora.assistance.domain;

/**
 * RN14: the tokens a conversation may spend with the model, the rounds of the tool loop included. A conversation that
 * has spent them goes to a person, before the next call to the model.
 */
public record TokenBudget(int tokens) {

    public TokenBudget {
        if (tokens <= 0) {
            throw new IllegalArgumentException("a token budget must be positive");
        }
    }

    public boolean allows(int spent) {
        return spent < tokens;
    }
}
