package br.com.aurora.assistance;

import br.com.aurora.assistance.application.AssistantModel;
import br.com.aurora.assistance.application.AssistantModelContract;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Import;

/**
 * Not part of the build: the contract of the port with the provider of application.yaml, the Ollama API by default.
 * Run it with -Dtest=ProviderContractCheck -Dsurefire.failIfNoSpecifiedTests=false; with the OpenAI API, add
 * -Dspring.ai.model.chat=openai.
 */
@SpringBootTest
// The assistant does not answer without the tools of the policy (lesson 12-04).
@Import(TestPolicyServer.class)
class ProviderContractCheck extends AssistantModelContract {

    @Autowired
    AssistantModel assistantModel;

    private final List<ConfigurableApplicationContext> outOfReach = new ArrayList<>();

    @Override
    protected AssistantModel model() {
        return assistantModel;
    }

    // The same application, with both providers pointing at a port where nothing listens.
    @Override
    protected AssistantModel unreachable() {
        // As arguments: properties(…) would only be defaults, and application.yaml would win over them.
        ConfigurableApplicationContext context = new SpringApplicationBuilder(AssistanceApplication.class)
                .web(WebApplicationType.NONE)
                .run(
                        "--spring.ai.ollama.base-url=http://localhost:1",
                        "--spring.ai.openai.base-url=http://localhost:1/v1");
        outOfReach.add(context);
        return context.getBean(AssistantModel.class);
    }

    // qwen3:8b on 4 CPUs: about 12 s for an answer of 60 parts (lesson 06-11), with room for a longer one.
    @Override
    protected Duration patience() {
        return Duration.ofSeconds(60);
    }

    @AfterEach
    void closeTheContexts() {
        outOfReach.forEach(ConfigurableApplicationContext::close);
    }
}
