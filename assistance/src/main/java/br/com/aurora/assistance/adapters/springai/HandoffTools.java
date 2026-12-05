package br.com.aurora.assistance.adapters.springai;

import br.com.aurora.assistance.application.AgentName;
import br.com.aurora.assistance.application.Handoffs;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;

/**
 * Adapter: the tools a model calls to hand the conversation to the other agent (lesson 15-05; D113). Each agent gets
 * the one of its list: the notice agent hands off to the assistant, the assistant to the notice agent. The tool only
 * asks; the use case hands the conversation off, after the turn of the model.
 */
public final class HandoffTools {

    private final Handoffs handoffs;

    public HandoffTools(Handoffs handoffs) {
        this.handoffs = handoffs;
    }

    @Tool(
            name = "handOffToAssistant",
            returnDirect = true,
            description = "Passa a conversa ao atendimento de dúvidas da Aurora. Use quando o segurado fizer uma"
                    + " pergunta, sobre coberturas, franquias, documentos ou o andamento de um sinistro, em vez de"
                    + " avisar um sinistro.")
    public String handOffToAssistant(ToolContext context) {
        handoffs.ask(ToolConversations.of(context), AgentName.ASSISTANT);
        return "Conversa passada ao atendimento de dúvidas.";
    }

    @Tool(
            name = "handOffToNotice",
            returnDirect = true,
            description = "Passa a conversa ao agente de aviso de sinistro da Aurora. Use quando o segurado quiser"
                    + " avisar um sinistro, ou continuar um aviso que começou.")
    public String handOffToNotice(ToolContext context) {
        handoffs.ask(ToolConversations.of(context), AgentName.NOTICE);
        return "Conversa passada ao agente de aviso.";
    }
}
