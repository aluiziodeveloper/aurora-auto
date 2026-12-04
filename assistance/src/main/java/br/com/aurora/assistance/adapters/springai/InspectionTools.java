package br.com.aurora.assistance.adapters.springai;

import br.com.aurora.assistance.application.ClaimInspections;
import br.com.aurora.assistance.application.ConversationClaims;
import br.com.aurora.assistance.application.NoticeReceipts;
import br.com.aurora.assistance.domain.ConversationId;
import br.com.aurora.assistance.domain.InspectionOutcome;
import java.util.Optional;
import java.util.UUID;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;

/**
 * Adapter: the inspection of the claim of the conversation, as a tool of the notice agent (RF03; lesson 12-07; D82).
 * The tool has no parameter: the model never writes the number of a claim, and the code takes the one this
 * conversation reported.
 */
public final class InspectionTools {

    private final ConversationClaims claims;
    private final ClaimInspections inspections;
    private final NoticeReceipts receipts;

    public InspectionTools(ConversationClaims claims, ClaimInspections inspections, NoticeReceipts receipts) {
        this.claims = claims;
        this.inspections = inspections;
        this.receipts = receipts;
    }

    @Tool(
            name = "scheduleInspection",
            description = "Pede a vistoria do veículo do sinistro que esta conversa registrou. Use depois do aviso"
                    + " registrado, quando o segurado pedir a vistoria ou aceitar quando você oferecer. Não recebe o"
                    + " número do sinistro: a Aurora sabe qual é.")
    public ToolResult<InspectionOutcome> scheduleInspection(ToolContext context) {
        ConversationId conversation = ToolConversations.of(context);
        Optional<UUID> claim = claims.of(conversation);
        if (claim.isEmpty()) {
            return new ToolResult.Problem<>(
                    "Esta conversa ainda não registrou um aviso de sinistro.",
                    "Registre o aviso antes: pergunte ao segurado o que falta.");
        }
        return switch (inspections.start(claim.get())) {
            case SCHEDULED -> {
                receipts.keep(conversation, "Vistoria pedida para o sinistro " + claim.get() + ".");
                yield new ToolResult.Answer<>(InspectionOutcome.SCHEDULED);
            }
            case ALREADY_UNDER_WAY ->
                new ToolResult.Problem<>(
                        "A vistoria desse sinistro já foi pedida.",
                        "Diga ao segurado que a vistoria já foi pedida. Não chame de novo.");
        };
    }
}
