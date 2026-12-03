package br.com.aurora.policy.adapters.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import io.modelcontextprotocol.modern.McpException;
import io.modelcontextprotocol.modern.McpSchema.PromptMessage;
import io.modelcontextprotocol.modern.McpSchema.Role;
import io.modelcontextprotocol.modern.McpSchema.TextContent;
import org.junit.jupiter.api.Test;

/**
 * A prompt is a message the insured chooses in a menu, and the policy team writes (ADR 0009, decision 4). It steers to
 * one call of listCoverages, and not one call per coverage (lesson 08-04).
 */
class PolicyPromptsTest {

    PolicyPrompts prompts = new PolicyPrompts();

    @Test
    void theQuestionOfTheMenuIsAMessageOfTheInsuredWithTheNumberTheyWrote() {
        assertThat(prompts.myCoverages("AUR-2026-000123").messages())
                .containsExactly(new PromptMessage(
                        Role.USER,
                        TextContent.builder("Quais coberturas a minha apólice AUR-2026-000123 tem hoje, e qual é a"
                                        + " franquia de cada uma?")
                                .build()));
    }

    // The spec: an invalid argument of a prompt is the error -32602. The menu shows the message to the insured.
    @Test
    void aMalformedNumberIsAnInvalidArgument() {
        McpException error = catchThrowableOfType(McpException.class, () -> prompts.myCoverages("AUR-2026-12345"));

        assertThat(error.error().code()).isEqualTo(-32602);
        assertThat(error.error().message())
                .isEqualTo("AUR-2026-12345 não é um número de apólice: ele tem AUR, o ano com quatro dígitos e seis"
                        + " dígitos.");
    }
}
