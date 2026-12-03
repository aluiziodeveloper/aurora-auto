package br.com.aurora.assistance.adapters.springai;

import br.com.aurora.assistance.application.AuroraDocuments;
import br.com.aurora.assistance.domain.DocumentAnswer;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

/**
 * Adapter: the documents of the Aurora as a tool of the model (lesson 09-11). The model decides when a question needs
 * them; a question about the policy, or a greeting, searches nothing.
 */
public final class DocumentTools {

    private final AuroraDocuments documents;

    public DocumentTools(AuroraDocuments documents) {
        this.documents = documents;
    }

    // Measured by DocumentWiringCheck (lesson 09-11): with this description or the first one, qwen3:8b called the tool
    // only when the system prompt names it (v8), in 1 or 2 of 4 questions about the documents; this one says when to
    // use
    // it, as the descriptions of lesson 08-05.
    @Tool(
            name = "consultDocuments",
            description = "Consulta as condições gerais da Aurora e as normas da SUSEP. Use em toda dúvida sobre o"
                    + " seguro de automóvel que não depende da apólice do segurado: o que uma cobertura inclui ou"
                    + " exclui, prazos da seguradora, definições, direitos e obrigações. Nunca responda essas dúvidas"
                    + " de memória. Devolve a resposta e as fontes de onde ela vem.")
    public ToolResult<DocumentAnswer> consultDocuments(
            @ToolParam(description = "A dúvida do segurado, numa frase, sem nome, CPF, telefone nem placa")
                    String question) {
        return documents
                .answer(question)
                .<ToolResult<DocumentAnswer>>map(ToolResult.Answer::new)
                .orElseGet(() -> new ToolResult.Problem<>(
                        "Os documentos da Aurora não respondem a essa dúvida.",
                        "Não responda com o que você sabe de fora deles. Diga que um atendente da Aurora vai"
                                + " confirmar."));
    }
}
