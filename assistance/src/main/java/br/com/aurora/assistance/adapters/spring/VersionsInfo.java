package br.com.aurora.assistance.adapters.spring;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.boot.actuate.info.Info;
import org.springframework.boot.actuate.info.InfoContributor;
import org.springframework.core.env.Environment;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;

/**
 * What is running (lesson 18-06), in /actuator/info: the model, the file of each prompt, and the tools of the servers of
 * the Aurora this build was evaluated with (aurora-tools.sha256). Read once, at startup: it is what was loaded.
 */
final class VersionsInfo implements InfoContributor {

    // The prompt of each agent, by the property that chooses it (application.yaml).
    static final Map<String, String> PROMPTS = Map.of(
            "assistant", "aurora.assistance.system-prompt",
            "notice-agent", "aurora.assistance.notice-agent-prompt",
            "notice-extraction", "aurora.assistance.notice-extraction-prompt",
            "specialist-coverage", "aurora.assistance.specialists.coverage.prompt",
            "specialist-inspection", "aurora.assistance.specialists.inspection.prompt",
            "cited-answer", "aurora.assistance.cited-answer-prompt");

    private final Map<String, Object> versions;

    VersionsInfo(Environment environment, ResourceLoader resources) {
        Map<String, String> model = new TreeMap<>();
        model.put("chat", environment.getRequiredProperty("spring.ai.ollama.chat.model"));
        if (!environment.getProperty("aurora.assistance.model.standby.url", "").isBlank()) {
            model.put("standby", environment.getRequiredProperty("aurora.assistance.model.standby.model"));
        }
        Map<String, String> prompts = new TreeMap<>();
        PROMPTS.forEach((agent, property) -> prompts.put(
                agent,
                resources.getResource(environment.getRequiredProperty(property)).getFilename()));
        this.versions = Map.of("model", model, "prompts", prompts, "tools", tools(resources));
    }

    // The contract, in the format of sha256sum: "<hash>  <connection>/<tool>" on each line.
    private static Map<String, String> tools(ResourceLoader resources) {
        Resource contract = resources.getResource("classpath:aurora-tools.sha256");
        Map<String, String> tools = new TreeMap<>();
        try (InputStream file = contract.getInputStream()) {
            new String(file.readAllBytes(), StandardCharsets.UTF_8)
                    .lines()
                    .filter(line -> !line.isBlank() && !line.startsWith("#"))
                    .forEach(line -> tools.put(line.substring(66), line.substring(0, 64)));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return tools;
    }

    @Override
    public void contribute(Info.Builder builder) {
        builder.withDetail("versions", versions);
    }
}
