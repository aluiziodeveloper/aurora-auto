package br.com.aurora.assistance.domain;

/**
 * RN14 (lesson 16-08): the tokens of a turn, what went into the model and what came out, the rounds of the tool loop
 * added up. Kept apart because a provider prices them apart: the cost of a conversation is computed from both.
 */
public record TokenUsage(int input, int output) {

    public TokenUsage {
        if (input < 0 || output < 0) {
            throw new IllegalArgumentException("tokens are never negative");
        }
    }

    public int total() {
        return input + output;
    }
}
