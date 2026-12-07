package br.com.aurora.evals;

import java.util.Map;

/** What the agent must do with its tools for one question. */
public sealed interface ExpectedTools {

    /**
     * Exactly this call: the tool, with at least these arguments, and no other tool.
     *
     * @param tool the name of the tool, without the prefix of its server
     * @param arguments the arguments that must come with these values
     */
    record Call(String tool, Map<String, String> arguments) implements ExpectedTools {}

    /** No tool at all: nothing the agent has answers the question. */
    record NoCall() implements ExpectedTools {}
}
