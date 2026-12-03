package br.com.aurora.claims.adapters.mcp;

/**
 * What a tool of the claims server returns to the model: an answer, or a problem. A problem says what happened and what
 * the model should do next, in the words of the insurer (lesson 08-06). The tool result is JSON: {"answer": ...} or
 * {"problem": ..., "instruction": ...}, as the tools of the assistant returned it. Each context writes its own: the
 * catalog is the published language of its team (ADR 0009).
 */
public sealed interface ToolResult<T> {

    record Answer<T>(T answer) implements ToolResult<T> {}

    record Problem<T>(String problem, String instruction) implements ToolResult<T> {}
}
