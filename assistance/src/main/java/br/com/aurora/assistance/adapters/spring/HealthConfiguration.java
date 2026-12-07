package br.com.aurora.assistance.adapters.spring;

import java.time.Duration;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.actuate.info.InfoContributor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.io.ResourceLoader;

/**
 * The health of the assistance (lesson 18-04): the component model, by the name of its bean. And what is running
 * (lesson 18-06): the versions in /actuator/info.
 */
@Configuration(proxyBeanMethods = false)
class HealthConfiguration {

    @Bean
    OllamaModelHealth modelHealthIndicator(
            @Value("${spring.ai.ollama.base-url}") String baseUrl,
            @Value("${spring.ai.ollama.chat.model}") String chatModel,
            @Value("${spring.ai.ollama.embedding.model}") String embeddingModel,
            @Value("${aurora.assistance.health.model-deadline}") Duration deadline) {
        return new OllamaModelHealth(baseUrl, List.of(chatModel, embeddingModel), deadline);
    }

    @Bean
    InfoContributor versionsInfo(Environment environment, ResourceLoader resources) {
        return new VersionsInfo(environment, resources);
    }
}
