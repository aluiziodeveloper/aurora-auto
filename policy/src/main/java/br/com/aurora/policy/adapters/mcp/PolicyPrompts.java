package br.com.aurora.policy.adapters.mcp;

import br.com.aurora.policy.domain.PolicyNumber;
import io.modelcontextprotocol.modern.McpException;
import io.modelcontextprotocol.modern.McpSchema.GetPromptResult;
import io.modelcontextprotocol.modern.McpSchema.PromptMessage;
import io.modelcontextprotocol.modern.McpSchema.Role;
import io.modelcontextprotocol.modern.McpSchema.TextContent;
import java.util.List;
import org.springframework.ai.mcp.annotation.McpArg;
import org.springframework.ai.mcp.annotation.McpPrompt;

/**
 * The prompts of the policy server: messages the insured chooses in a menu of the assistant, and not the model (ADR
 * 0009, decision 4). The server writes the message; the person decides when to send it.
 */
public final class PolicyPrompts {

    @McpPrompt(
            name = "myCoverages",
            title = "Minhas coberturas",
            description = "Pergunta quais coberturas a apólice do segurado tem hoje, com a franquia de cada uma.")
    public GetPromptResult myCoverages(
            @McpArg(
                            name = "policyNumber",
                            description = "Número da apólice, como o segurado escreveu: AUR, o ano com quatro dígitos"
                                    + " e seis dígitos, separados por hífen",
                            required = true)
                    String policyNumber) {
        try {
            PolicyNumber.parse(policyNumber);
        } catch (IllegalArgumentException malformed) {
            throw McpException.invalidParams(policyNumber
                    + " não é um número de apólice: ele tem AUR, o ano com quatro dígitos e seis dígitos.");
        }
        // A prompt that returns a String becomes a message of the assistant (lesson 11-06): the role is written here.
        String question =
                "Quais coberturas a minha apólice " + policyNumber + " tem hoje, e qual é a franquia de cada uma?";
        return GetPromptResult.builder(List.of(new PromptMessage(
                        Role.USER, TextContent.builder(question).build())))
                .description("Minhas coberturas")
                .build();
    }
}
