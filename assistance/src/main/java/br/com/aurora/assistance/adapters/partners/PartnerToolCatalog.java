package br.com.aurora.assistance.adapters.partners;

import io.modelcontextprotocol.modern.McpSchema;
import io.modelcontextprotocol.modern.client.McpSyncClient;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import tools.jackson.databind.cfg.JsonNodeFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * RN15, the second half (lesson 14-08): the catalog of a partner is pinned by hash when it is accredited. Before each
 * call, the layer reads the catalog the partner publishes now, and a tool whose definition is not the one approved is
 * not called: not the description, not the schema, not the hints. The hash is the SHA-256 of the canonical JSON of the
 * tool, keys in order and no spaces, the calculation of lesson 10-06 (ADR 0009, decision 7).
 */
public final class PartnerToolCatalog {

    private static final Log log = LogFactory.getLog(PartnerToolCatalog.class);

    private static final JsonMapper CANONICAL =
            JsonMapper.builder().enable(JsonNodeFeature.WRITE_PROPERTIES_SORTED).build();

    private final String connection;
    private final Map<String, String> approved;
    private final Supplier<List<McpSchema.Tool>> published;

    /**
     * @param connection the name of the connection of the partner
     * @param approved the hash approved for each tool the Aurora calls, by name
     * @param published the catalog the partner publishes, read again at each call
     */
    public PartnerToolCatalog(
            String connection, Map<String, String> approved, Supplier<List<McpSchema.Tool>> published) {
        this.connection = connection;
        this.approved = Map.copyOf(approved);
        this.published = published;
    }

    /** The catalog of a connection, listed again at each call: the cache of the client would hide a change. */
    public static PartnerToolCatalog of(String connection, Map<String, String> approved, McpSyncClient client) {
        return new PartnerToolCatalog(
                connection,
                approved,
                () -> client.listTools().skipCache().list().tools());
    }

    public boolean approves(String name) {
        Optional<McpSchema.Tool> tool = published.get().stream()
                .filter(candidate -> candidate.name().equals(name))
                .findFirst();
        if (tool.isEmpty()) {
            log.warn("The tool " + name + " is not in the catalog of " + connection + ": it is not called.");
            return false;
        }
        String hash = hash(tool.get());
        if (hash.equals(approved.get(name))) {
            return true;
        }
        // What a person needs to approve it again: the hash and the tool as the partner publishes it now.
        log.warn("The tool " + name + " of " + connection + " is not the one approved, and stays blocked until a new"
                + " approval. Published: sha256 " + hash + " " + canonical(tool.get()) + "; approved: "
                + approved.getOrDefault(name, "none"));
        return false;
    }

    public static String canonical(McpSchema.Tool tool) {
        return CANONICAL.writeValueAsString(CANONICAL.valueToTree(tool));
    }

    public static String hash(McpSchema.Tool tool) {
        try {
            return HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256")
                            .digest(canonical(tool).getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("every JVM has SHA-256", e);
        }
    }
}
