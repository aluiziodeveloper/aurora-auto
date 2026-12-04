package br.com.aurora.assistance;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;

/**
 * The two partners of module 11 in the JVM of the tests, each an MCP server of its own on a free port, with the catalog
 * of the partner and the answer a test chooses. The connections repair-shop and tow of the assistant point to them
 * (lesson 12-03).
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestPartners {

    private static final ConfigurableApplicationContext REPAIR_SHOP =
            TestMcpServers.start(TestRepairShopApplication.class, "oficina-centro");

    private static final ConfigurableApplicationContext TOW =
            TestMcpServers.start(TestTowApplication.class, "guincho-rapido");

    @Bean
    TestRepairShopApplication.Shop partnerShop() {
        return REPAIR_SHOP.getBean(TestRepairShopApplication.Shop.class);
    }

    @Bean
    TestTowApplication.Tow partnerTow() {
        return TOW.getBean(TestTowApplication.Tow.class);
    }

    @Bean
    ReceivedAuthorizations repairShopAuthorizations() {
        return TestMcpServers.authorizations(REPAIR_SHOP);
    }

    @Bean
    ReceivedAuthorizations towAuthorizations() {
        return TestMcpServers.authorizations(TOW);
    }

    @Bean
    DynamicPropertyRegistrar partnerUrls() {
        String shop = TestMcpServers.port(REPAIR_SHOP);
        String tow = TestMcpServers.port(TOW);
        return registry -> {
            registry.add(
                    "spring.ai.mcp.client.streamable-http.connections.repair-shop.url",
                    () -> "http://localhost:" + shop);
            registry.add("spring.ai.mcp.client.streamable-http.connections.tow.url", () -> "http://localhost:" + tow);
        };
    }
}
