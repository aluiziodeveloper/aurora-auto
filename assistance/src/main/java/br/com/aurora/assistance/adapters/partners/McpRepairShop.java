package br.com.aurora.assistance.adapters.partners;

import br.com.aurora.assistance.application.RepairShop;
import br.com.aurora.assistance.domain.ShopEstimate;
import io.modelcontextprotocol.modern.McpSchema;
import io.modelcontextprotocol.modern.client.McpSyncClient;
import io.modelcontextprotocol.modern.client.transport.McpHttpStatusException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import tools.jackson.databind.json.JsonMapper;

/**
 * The shop of the connection repair-shop, through the tool submitRepairEstimate of its catalog (lesson 11-11). The
 * answer of the shop is JSON inside a text; the layer reads the fields the Aurora uses and leaves the rest out.
 */
public final class McpRepairShop implements RepairShop {

    private static final Log log = LogFactory.getLog(McpRepairShop.class);

    private static final String SUBMIT = "submitRepairEstimate";

    private final McpSyncClient shop;
    private final PartnerToolCatalog catalog;
    private final JsonMapper json;

    public McpRepairShop(McpSyncClient shop, PartnerToolCatalog catalog, JsonMapper json) {
        this.shop = shop;
        this.catalog = catalog;
        this.json = json;
    }

    // The estimate in the words of the shop: the fields the Aurora reads. Whatever else it sends is not read, the total
    // of the shop included: the Aurora adds up the items (lesson 15-13).
    record ShopAnswer(String estimateNumber, List<ShopItem> items) {}

    record ShopItem(String description, BigDecimal amount) {}

    @Override
    public Optional<ShopEstimate> estimate(String claimNumber, String plate) {
        try {
            return ask(claimNumber, plate);
        } catch (McpHttpStatusException refused) {
            // The gateway of the partners refuses a tool or a partner that is not accredited (lesson 18-07): an
            // answer, like the refusal of the shop, and not a failure of the Aurora.
            log.warn("The estimate of the claim " + claimNumber + " was refused with HTTP " + refused.statusCode()
                    + ": " + refused.body());
            return Optional.empty();
        }
    }

    private Optional<ShopEstimate> ask(String claimNumber, String plate) {
        // RN15: a tool that is not the one approved is not called, and the claim and the plate stay in the Aurora.
        if (!catalog.approves(SUBMIT)) {
            return Optional.empty();
        }
        McpSchema.CallToolResult result = shop.tool(SUBMIT)
                .arguments(Map.of("claimNumber", claimNumber, "plate", plate))
                .call();
        String text = text(result);
        if (Boolean.TRUE.equals(result.isError())) {
            // The words of the shop stay in the log, for whoever looks after the partner; the model never reads them.
            log.warn("The shop refused the estimate of the claim " + claimNumber + ": "
                    + text.lines().findFirst().orElse(""));
            return Optional.empty();
        }
        ShopAnswer answer = json.readValue(text, ShopAnswer.class);
        // RN15: the texts of the shop pass through the rule of the Aurora before the model reads them (lesson 14-07).
        return Optional.of(ShopEstimate.fromPartner(
                claimNumber,
                answer.estimateNumber(),
                answer.items().stream()
                        .map(item -> ShopEstimate.Item.fromPartner(item.description(), item.amount()))
                        .toList()));
    }

    private static String text(McpSchema.CallToolResult result) {
        return result.content().stream()
                .filter(McpSchema.TextContent.class::isInstance)
                .map(content -> ((McpSchema.TextContent) content).text())
                .collect(Collectors.joining("\n"));
    }
}
