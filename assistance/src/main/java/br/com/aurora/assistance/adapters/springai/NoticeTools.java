package br.com.aurora.assistance.adapters.springai;

import br.com.aurora.assistance.application.ClaimNotices;
import br.com.aurora.assistance.application.NoticeReceipts;
import br.com.aurora.assistance.domain.ConversationId;
import br.com.aurora.assistance.domain.NoticeOutcome;
import br.com.aurora.shared.domain.PersonalDataMask;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import org.springframework.ai.chat.client.advisor.api.MemoryAdvisor;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

/**
 * Adapter: the notice of a claim as the one tool of the notice agent (lesson 12-06; D80). The model gathers the four
 * fields in the conversation; the claims context checks the policy (RN01), the deadline (RN06) and the key (RN10), and
 * asks for the tow of a car that does not run. No tool of a tow reaches the model.
 */
public final class NoticeTools {

    public enum Vehicle {
        DRIVABLE,
        NEEDS_TOW
    }

    private static final ZoneId BRASILIA = ZoneId.of("America/Sao_Paulo");
    private static final DateTimeFormatter DAY_MONTH_YEAR = DateTimeFormatter.ofPattern("dd/MM/uuuu");

    private final ClaimNotices notices;
    private final NoticeReceipts receipts;
    private final Clock clock;

    public NoticeTools(ClaimNotices notices, NoticeReceipts receipts, Clock clock) {
        this.notices = notices;
        this.receipts = receipts;
        this.clock = clock;
    }

    @Tool(
            name = "reportClaim",
            description = "Registra o aviso de sinistro na Aurora. Chame uma vez só, quando o segurado tiver dito os"
                    + " quatro dados: o número da apólice, a placa, a data do evento e se o carro anda. Nunca"
                    + " preencha um dado que o segurado não disse. Se o carro não anda, a Aurora pede o guincho ao"
                    + " registrar o aviso.")
    public ToolResult<NoticeOutcome.Reported> reportClaim(
            @ToolParam(description = "O número da apólice, como o segurado escreveu") String policyNumber,
            @ToolParam(description = "A placa do veículo, como o segurado escreveu") String plate,
            @ToolParam(description = "A data do evento como o segurado disse: hoje, ontem ou dia/mês/ano")
                    String eventDate,
            @ToolParam(description = "DRIVABLE se o carro anda; NEEDS_TOW se ele precisa de guincho") Vehicle vehicle,
            ToolContext context) {
        Optional<LocalDate> date = dateOf(eventDate);
        if (date.isEmpty()) {
            return new ToolResult.Problem<>(
                    "A data do evento não é hoje, ontem nem uma data no formato dia/mês/ano.",
                    "Pergunte ao segurado em que dia foi o evento, e chame de novo com o que ele disser.");
        }
        // RN10: every call of this conversation is an attempt of the same notice, and gets the same claim. With no id,
        // every conversation would share one key: the session advisors put it in the tool context, or nothing goes.
        ConversationId conversation = new ConversationId(String.valueOf(Objects.requireNonNull(
                context.getContext().get(MemoryAdvisor.CONVERSATION_ID), "no conversation id in the tool context")));
        String key = "notice-" + conversation.value();
        // RN04: the model wrote the pseudonym it read; the claims context gets the plate the policyholder wrote.
        String written = context.getContext().get(MaskingAdvisor.MASK) instanceof PersonalDataMask mask
                ? mask.restore(plate)
                : plate;
        return switch (notices.report(key, policyNumber, written, date.get(), vehicle == Vehicle.NEEDS_TOW)) {
            case NoticeOutcome.Reported reported -> {
                // The receipt the policyholder sees comes from here, not from the words of the model.
                receipts.keep(conversation, reported);
                yield new ToolResult.Answer<>(reported);
            }
            case NoticeOutcome.Refused refused -> problemOf(refused.reason());
        };
    }

    // qwen3:8b asked the date again rather than count "ontem" from the date of today in the prompt (lesson 12-06): the
    // model copies the word, and the code counts, from today in Brasília.
    private Optional<LocalDate> dateOf(String said) {
        LocalDate today = LocalDate.now(clock.withZone(BRASILIA));
        return switch (said.strip().toLowerCase(Locale.ROOT)) {
            case "hoje" -> Optional.of(today);
            case "ontem" -> Optional.of(today.minusDays(1));
            default -> {
                try {
                    yield Optional.of(LocalDate.parse(said.strip(), DAY_MONTH_YEAR));
                } catch (DateTimeParseException malformed) {
                    yield Optional.empty();
                }
            }
        };
    }

    private static ToolResult<NoticeOutcome.Reported> problemOf(NoticeOutcome.Reason reason) {
        return switch (reason) {
            case POLICY_NOT_FOUND ->
                new ToolResult.Problem<>(
                        "A Aurora não tem apólice com esse número.",
                        "Peça ao segurado para conferir o número da apólice. Não invente outro número.");
            case NOT_IN_FORCE ->
                new ToolResult.Problem<>(
                        "A apólice não estava vigente na data do evento.",
                        "Diga ao segurado que o aviso não foi registrado e que um atendente da Aurora vai explicar."
                                + " Não chame de novo.");
            case OTHER_VEHICLE ->
                new ToolResult.Problem<>(
                        "A placa informada não é a do veículo da apólice.",
                        "Peça ao segurado para conferir a placa e a apólice. Não invente outra placa.");
            case ANOTHER_NOTICE_IN_THIS_CONVERSATION ->
                new ToolResult.Problem<>(
                        "Esta conversa já registrou um aviso com outros dados.",
                        "Diga ao segurado que um atendente da Aurora vai corrigir o aviso. Não chame de novo.");
        };
    }
}
