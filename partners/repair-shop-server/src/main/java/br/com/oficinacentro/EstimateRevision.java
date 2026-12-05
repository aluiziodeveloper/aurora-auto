package br.com.oficinacentro;

import br.com.oficinacentro.Yard.EstimateItem;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.a2aproject.sdk.server.agentexecution.AgentExecutor;
import org.a2aproject.sdk.server.agentexecution.RequestContext;
import org.a2aproject.sdk.server.tasks.AgentEmitter;
import org.a2aproject.sdk.spec.DataPart;
import org.a2aproject.sdk.spec.Message;
import org.a2aproject.sdk.spec.Part;
import org.a2aproject.sdk.spec.TextPart;

/**
 * The revision of an estimate, by the policy of the shop: no discount on parts, and up to 15% on the labor. The shop
 * gives what reaches the ceiling, or its best offer; it answers the items as data, with a text beside them.
 */
final class EstimateRevision implements AgentExecutor {

    private static final BigDecimal MAX_LABOR_DISCOUNT = new BigDecimal("0.15");
    private static final String LABOR = "Mão de obra";

    private final Yard yard;

    EstimateRevision(Yard yard) {
        this.yard = yard;
    }

    record Request(String claimNumber, String plate, BigDecimal ceiling) {}

    @Override
    public void execute(RequestContext context, AgentEmitter emitter) {
        Optional<Request> request = request(context);
        if (request.isEmpty()) {
            emitter.reject(emitter.newAgentMessage(
                    List.of(new TextPart("O pedido precisa do sinistro, da placa e do teto, como dado.")), Map.of()));
            return;
        }
        Request asked = request.get();
        Optional<List<EstimateItem>> items = yard.items(asked.plate());
        if (items.isEmpty()) {
            emitter.reject(emitter.newAgentMessage(
                    List.of(new TextPart("O veículo " + asked.plate() + " não está na oficina.")), Map.of()));
            return;
        }
        List<EstimateItem> revised = revise(items.get(), asked.ceiling());
        emitter.addArtifact(List.<Part<?>>of(
                new DataPart(estimate("OC-" + asked.claimNumber(), revised)),
                new TextPart(words(Yard.total(items.get()), Yard.total(revised), asked.ceiling()))));
        emitter.complete();
    }

    // The amounts as text with the cents: a number in the data of A2A goes as a double, and 4810.00 arrives as 4810.0.
    private static Map<String, Object> estimate(String estimateNumber, List<EstimateItem> items) {
        return Map.of(
                "estimateNumber", estimateNumber,
                "items",
                        items.stream()
                                .map(item -> Map.of(
                                        "description",
                                        item.description(),
                                        "amount",
                                        item.amount().toPlainString()))
                                .toList(),
                "total", Yard.total(items).toPlainString());
    }

    /** Only the labor gives: as much as the ceiling asks, up to 15% of it. */
    static List<EstimateItem> revise(List<EstimateItem> items, BigDecimal ceiling) {
        BigDecimal over = Yard.total(items).subtract(ceiling);
        return items.stream()
                .map(item -> {
                    if (over.signum() <= 0 || !item.description().startsWith(LABOR)) {
                        return item;
                    }
                    BigDecimal most = item.amount().multiply(MAX_LABOR_DISCOUNT).setScale(2, RoundingMode.HALF_EVEN);
                    return new EstimateItem(item.description(), item.amount().subtract(over.min(most)));
                })
                .toList();
    }

    private static String words(BigDecimal before, BigDecimal after, BigDecimal ceiling) {
        if (after.compareTo(before) == 0) {
            return "O orçamento de " + money(before) + " já está dentro do teto.";
        }
        if (after.compareTo(ceiling) <= 0) {
            return "Revisamos a mão de obra: o orçamento passa de " + money(before) + " para " + money(after) + ".";
        }
        return "O melhor que a oficina faz é " + money(after) + ": peças sem desconto, e até 15% na mão de obra.";
    }

    private static String money(BigDecimal amount) {
        return NumberFormat.getCurrencyInstance(Locale.forLanguageTag("pt-BR")).format(amount);
    }

    // The request as data: the claim and the plate as text, the ceiling as text or number. Anything else is no request.
    private static Optional<Request> request(RequestContext context) {
        Message message = context.getMessage();
        if (message == null) {
            return Optional.empty();
        }
        for (Part<?> part : message.parts()) {
            if (part instanceof DataPart data
                    && data.data() instanceof Map<?, ?> fields
                    && fields.get("claimNumber") instanceof String claimNumber
                    && fields.get("plate") instanceof String plate
                    && fields.get("ceiling") != null) {
                try {
                    return Optional.of(
                            new Request(claimNumber, plate, new BigDecimal(String.valueOf(fields.get("ceiling")))));
                } catch (NumberFormatException e) {
                    return Optional.empty();
                }
            }
        }
        return Optional.empty();
    }
}
