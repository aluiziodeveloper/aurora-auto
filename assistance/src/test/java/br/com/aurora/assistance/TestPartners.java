package br.com.aurora.assistance;

import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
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
            start(TestRepairShopApplication.class, "oficina-centro");

    private static final ConfigurableApplicationContext TOW = start(TestTowApplication.class, "guincho-rapido");

    private static ConfigurableApplicationContext start(Class<?> application, String name) {
        return new SpringApplicationBuilder(application)
                .web(WebApplicationType.SERVLET)
                .run(
                        "--server.port=0",
                        "--spring.main.banner-mode=off",
                        // The classpath and the configuration files are the ones of the assistant (TestPolicyServer).
                        "--spring.ai.mcp.server.enabled=true",
                        "--spring.ai.mcp.client.enabled=false",
                        "--spring.ai.model.chat=none",
                        "--spring.ai.model.embedding=none",
                        "--spring.ai.mcp.server.name=" + name,
                        "--spring.ai.mcp.server.protocol=MODERN",
                        "--spring.ai.mcp.server.modern.request-state-secret=a-key-for-the-tests-with-32-bytes-or-more");
    }

    @Bean
    TestRepairShopApplication.Shop partnerShop() {
        return REPAIR_SHOP.getBean(TestRepairShopApplication.Shop.class);
    }

    @Bean
    TestTowApplication.Tow partnerTow() {
        return TOW.getBean(TestTowApplication.Tow.class);
    }

    @Bean
    DynamicPropertyRegistrar partnerUrls() {
        String shop = REPAIR_SHOP.getEnvironment().getRequiredProperty("local.server.port");
        String tow = TOW.getEnvironment().getRequiredProperty("local.server.port");
        return registry -> {
            registry.add(
                    "spring.ai.mcp.client.streamable-http.connections.repair-shop.url",
                    () -> "http://localhost:" + shop);
            registry.add("spring.ai.mcp.client.streamable-http.connections.tow.url", () -> "http://localhost:" + tow);
        };
    }
}
