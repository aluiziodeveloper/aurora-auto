package br.com.aurora.assistance;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.assistance.application.RepairShop;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Lesson 18-07: the gateway of the partners answers 403 to a tool that is not accredited, and 404 to a partner that is
 * not. A refusal is an answer, like the refusal of the shop itself: no estimate, and the reason in the log. Measured
 * through the gateway, the 403 reached the caller as an exception.
 */
@SpringBootTest
@Import(TestPolicyServer.class)
class PartnerRefusedTest {

    static final AtomicInteger REQUESTS = new AtomicInteger();

    // In the place of the gateway: every request refused, as for a partner whose accreditation was withdrawn.
    static final HttpServer GATEWAY = gateway();

    static HttpServer gateway() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            server.createContext("/", exchange -> {
                exchange.getRequestBody().readAllBytes();
                REQUESTS.incrementAndGet();
                byte[] body = "tools/call submitRepairEstimate is not accredited".getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(403, body.length);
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
    static void theShopThroughTheGateway(DynamicPropertyRegistry registry) {
        registry.add(
                "spring.ai.mcp.client.streamable-http.connections.repair-shop.url",
                () -> "http://localhost:" + GATEWAY.getAddress().getPort() + "/repair-shop");
    }

    @AfterAll
    static void stop() {
        GATEWAY.stop(0);
    }

    @Autowired
    RepairShop repairShop;

    @Test
    void aRefusalOfTheGatewayIsNoEstimate() {
        assertThat(repairShop.estimate("SIN-2026-000777", "BRA2E19")).isEmpty();
        assertThat(REQUESTS).as("the requests the gateway refused").hasPositiveValue();
    }
}
