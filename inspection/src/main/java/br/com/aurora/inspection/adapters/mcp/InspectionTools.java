package br.com.aurora.inspection.adapters.mcp;

import br.com.aurora.inspection.application.ScheduleInspection;
import br.com.aurora.inspection.domain.InspectionId;
import java.util.UUID;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;

/**
 * Inbound adapter: the tools of the inspection server. The first catalog with no tool of the assistant behind it,
 * written with the lessons of module 08: when to use, what each status means, and the code the model must not make up.
 * Not a @Component: the inspection server declares it.
 */
public final class InspectionTools {

    private final ScheduleInspection schedule;

    public InspectionTools(ScheduleInspection schedule) {
        this.schedule = schedule;
    }

    // Scheduling only adds: it changes no inspection that exists, so it is not destructive, and a claim has one
    // inspection, so a second call is the same inspection. The three tools so far have three sets of hints (ADR 0009).
    @McpTool(
            name = "scheduleInspection",
            annotations =
                    @McpTool.McpAnnotations(
                            readOnlyHint = false,
                            destructiveHint = false,
                            idempotentHint = true,
                            openWorldHint = false),
            description = "Agenda a vistoria do veículo de um sinistro já avisado. Use depois que o aviso do sinistro"
                    + " foi registrado. Um sinistro tem uma vistoria só: pedir de novo devolve a mesma vistoria, e não"
                    + " uma segunda. O status é SCHEDULED (a vistoria está agendada, e a Aurora entra em contato com o"
                    + " segurado).")
    public ToolResult<ScheduledInspection> scheduleInspection(
            @McpToolParam(
                            description = "Código do sinistro, como o aviso do sinistro devolveu: 36 caracteres, com"
                                    + " letras, números e hífens. Nunca use um código que você não recebeu")
                    String claimId,
            @McpToolParam(description = "Placa do veículo do sinistro, como está no aviso") String plate) {
        UUID claim;
        try {
            claim = UUID.fromString(claimId);
        } catch (IllegalArgumentException malformed) {
            return new ToolResult.Problem<>(
                    claimId + " não é um código de sinistro: ele tem 36 caracteres, com letras, números e hífens.",
                    "Use o código que o aviso do sinistro devolveu. Não tente outro código.");
        }
        InspectionId inspection = schedule.schedule(claim, plate);
        return new ToolResult.Answer<>(
                new ScheduledInspection(claimId, inspection.value().toString(), ScheduledInspection.Status.SCHEDULED));
    }
}
