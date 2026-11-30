package br.com.aurora.assistance.adapters.springai;

import org.springframework.ai.tool.execution.ToolExecutionException;
import org.springframework.ai.tool.execution.ToolExecutionExceptionProcessor;
import org.springframework.ai.util.json.JsonParser;
import tools.jackson.core.JacksonException;

/**
 * What the model reads when a tool fails before or outside the answer of its use case: a ToolResult.Problem, never the
 * message of the exception. The default processor of Spring AI returns that message, and the model read Java class
 * names, a null pointer and an example number in English (lesson 08-06). The exception goes to the log.
 */
public final class ToolProblems implements ToolExecutionExceptionProcessor {

    private static final System.Logger LOG = System.getLogger(ToolProblems.class.getName());

    @Override
    public String process(ToolExecutionException exception) {
        String tool = exception.getToolDefinition().name();
        if (!(exception.getCause() instanceof RuntimeException)) {
            // As the default processor does: an error or a checked exception is not the model's business.
            throw exception;
        }
        LOG.log(System.Logger.Level.WARNING, "Tool " + tool + " failed", exception);
        if (exception.getCause() instanceof JacksonException) {
            return JsonParser.toJson(new ToolResult.Problem<>(
                    "Os argumentos não seguem o esquema de " + tool + ".",
                    "Chame de novo só com os valores do esquema. Se o que o segurado perguntou não está entre eles, não"
                            + " chame a ferramenta: diga que um atendente da Aurora vai confirmar."));
        }
        return JsonParser.toJson(new ToolResult.Problem<>(
                "A ferramenta " + tool + " falhou por um erro da Aurora.",
                "Não chame de novo. Diga ao segurado que um atendente da Aurora vai confirmar."));
    }
}
