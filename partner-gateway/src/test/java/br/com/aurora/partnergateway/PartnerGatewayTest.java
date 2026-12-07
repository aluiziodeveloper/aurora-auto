package br.com.aurora.partnergateway;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Lesson 18-07: the gateway lets through only what was accredited. The MCP spec of 2026-07-28 mirrors the method and
 * the name of each request in headers, Mcp-Method and Mcp-Name, so that a gateway decides without reading the body; the
 * server refuses a header that differs from the body. The partner here is a fake, which records what it got.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"aurora.partners.repair-shop.tools=submitRepairEstimate", "aurora.partners.tow.tools="})
class PartnerGatewayTest {

    static final String MODERN = "2026-07-28";

    record Received(String path, String method, String name) {}

    static final List<Received> RECEIVED = new CopyOnWriteArrayList<>();

    static final HttpServer PARTNER = partner();

    static HttpServer partner() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            server.createContext("/", exchange -> {
                exchange.getRequestBody().readAllBytes();
                RECEIVED.add(new Received(
                        exchange.getRequestURI().getPath(),
                        exchange.getRequestHeaders().getFirst("Mcp-Method"),
                        exchange.getRequestHeaders().getFirst("Mcp-Name")));
                byte[] body = "{\"jsonrpc\":\"2.0\",\"id\":1,\"result\":{}}".getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
                exchange.close();
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @DynamicPropertySource
    static void thePartners(DynamicPropertyRegistry registry) {
        String url = "http://localhost:" + PARTNER.getAddress().getPort();
        registry.add("aurora.partners.repair-shop.url", () -> url);
        registry.add("aurora.partners.tow.url", () -> url);
    }

    @AfterAll
    static void stop() {
        PARTNER.stop(0);
    }

    @LocalServerPort
    int port;

    @BeforeEach
    void clean() {
        RECEIVED.clear();
    }

    HttpResponse<String> post(String path, String version, String method, String name) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .header("Mcp-Method", method)
                .POST(HttpRequest.BodyPublishers.ofString("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"" + method
                        + "\",\"params\":{\"name\":\"" + name + "\"}}"));
        if (!version.isEmpty()) {
            request.header("MCP-Protocol-Version", version);
        }
        if (!name.isEmpty()) {
            request.header("Mcp-Name", name);
        }
        return HttpClient.newHttpClient().send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void anAccreditedToolOfAnAccreditedPartnerGoesThrough() throws Exception {
        HttpResponse<String> response = post("/repair-shop/mcp", MODERN, "tools/call", "submitRepairEstimate");

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        assertThat(RECEIVED).containsExactly(new Received("/mcp", "tools/call", "submitRepairEstimate"));
    }

    @Test
    void theCatalogGoesThroughForEveryAccreditedPartner() throws Exception {
        assertThat(post("/repair-shop/mcp", MODERN, "tools/list", "").statusCode())
                .isEqualTo(200);
        assertThat(post("/tow/mcp", MODERN, "tools/list", "").statusCode()).isEqualTo(200);
        assertThat(RECEIVED).hasSize(2);
    }

    @Test
    void aToolNotAccreditedStopsAtTheGateway() throws Exception {
        assertThat(post("/repair-shop/mcp", MODERN, "tools/call", "getRepairStatus")
                        .statusCode())
                .isEqualTo(403);
        assertThat(post("/tow/mcp", MODERN, "tools/call", "dispatchTow").statusCode())
                .isEqualTo(403);
        assertThat(RECEIVED).isEmpty();
    }

    @Test
    void aMethodNotAccreditedStopsAtTheGateway() throws Exception {
        assertThat(post("/repair-shop/mcp", MODERN, "resources/read", "").statusCode())
                .isEqualTo(403);
        assertThat(RECEIVED).isEmpty();
    }

    @Test
    void aPartnerNotAccreditedHasNoRoute() throws Exception {
        assertThat(post("/malicious-shop/mcp", MODERN, "tools/list", "").statusCode())
                .isEqualTo(404);
        assertThat(RECEIVED).isEmpty();
    }

    // The headers are worth something only in a version where the server checks them against the body.
    @Test
    void aVersionWithNoCheckOfTheHeadersStopsAtTheGateway() throws Exception {
        assertThat(post("/repair-shop/mcp", "2025-11-25", "tools/call", "submitRepairEstimate")
                        .statusCode())
                .isEqualTo(400);
        assertThat(post("/repair-shop/mcp", "", "tools/call", "submitRepairEstimate")
                        .statusCode())
                .isEqualTo(400);
        assertThat(RECEIVED).isEmpty();
    }
}
