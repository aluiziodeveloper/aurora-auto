package br.com.aurora.assistance.adapters.springai;

/**
 * What a tool of the assistant returns to the model: the answer of a use case, or a problem. A problem says what
 * happened and what the model should do next, in the words of the insurer, with no Java and no number to copy (lesson
 * 08-06). The tool result is JSON: {"answer": ...} or {"problem": ..., "instruction": ...}.
 */
public sealed interface ToolResult<T> {

    record Answer<T>(T answer) implements ToolResult<T> {}

    record Problem<T>(String problem, String instruction) implements ToolResult<T> {}
}
