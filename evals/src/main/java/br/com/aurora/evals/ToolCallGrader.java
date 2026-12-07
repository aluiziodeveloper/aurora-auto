package br.com.aurora.evals;

import br.com.aurora.evals.ExpectedTools.Call;
import br.com.aurora.evals.ExpectedTools.NoCall;
import java.util.List;
import java.util.Map;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Grades the tool calls of one turn against what was expected: no model, the same grade every time. */
public final class ToolCallGrader {

    /**
     * One call the model asked for.
     *
     * @param name the tool, without the prefix of its server
     * @param arguments the arguments, as the JSON the model wrote
     */
    public record ToolCall(String name, String arguments) {}

    /**
     * The grade of a turn.
     *
     * @param passed the calls are the expected ones
     * @param reason what was wrong, or "ok"
     */
    public record Grade(boolean passed, String reason) {}

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private ToolCallGrader() {}

    public static Grade grade(ExpectedTools expected, List<ToolCall> calls) {
        return switch (expected) {
            case NoCall none ->
                calls.isEmpty()
                        ? new Grade(true, "ok")
                        : new Grade(
                                false,
                                "expected no tool, called " + calls.getFirst().name());
            case Call call -> {
                if (calls.isEmpty()) {
                    yield new Grade(false, "expected " + call.tool() + ", called no tool");
                }
                for (ToolCall made : calls) {
                    if (!made.name().equals(call.tool())) {
                        yield new Grade(false, "expected only " + call.tool() + ", also called " + made.name());
                    }
                }
                // As JSON, not as text: the model writes the arguments in any order and with any spacing.
                JsonNode made = JSON.readTree(calls.getFirst().arguments());
                for (Map.Entry<String, String> argument : call.arguments().entrySet()) {
                    JsonNode value = made.get(argument.getKey());
                    String got = value == null ? "nothing" : value.asString();
                    if (!argument.getValue().equals(got)) {
                        yield new Grade(false, argument.getKey() + " was " + got + ", expected " + argument.getValue());
                    }
                }
                yield new Grade(true, "ok");
            }
        };
    }
}
