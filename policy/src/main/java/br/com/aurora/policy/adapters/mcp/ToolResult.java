package br.com.aurora.policy.adapters.mcp;

/**
 * What a tool of the policy server returns to the model: an answer, or a problem. A problem says what happened and what
 * the model should do next, in the words of the insurer, with no Java and no number to copy (lesson 08-06). The tool
 * result is JSON: {"answer": ...} or {"problem": ..., "instruction": ...}, as the tools of the assistant returned it.
 */
public sealed interface ToolResult<T> {

    record Answer<T>(T answer) implements ToolResult<T> {}

    record Problem<T>(String problem, String instruction) implements ToolResult<T> {}
}
