package br.com.aurora.assistance.adapters.spring;

import br.com.aurora.assistance.adapters.springai.StandbyChatModel;
import io.micrometer.observation.ObservationRegistry;
import java.net.http.HttpClient;
import java.net.http.HttpTimeoutException;
import java.time.Clock;
import java.time.Duration;
import org.springframework.ai.model.ollama.autoconfigure.OllamaConnectionDetails;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.ai.ollama.api.OllamaApi;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.ai.retry.TransientAiException;
import org.springframework.ai.retry.autoconfigure.SpringAiRetryProperties;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.ResponseErrorHandler;
import org.springframework.web.client.RestClient;

/**
 * The calls to the model in production (lesson 18-05). In INC-18 the model held each call until the server closed it,
 * the retry sent the call again, and the turn took twice the wait (lesson 18-01): with a server that never closes, the
 * turn would never end.
 */
@Configuration(proxyBeanMethods = false)
class ModelConfiguration {

    // A deadline for each call to the Ollama, chat and embeddings: aurora.assistance.model.deadline. The address comes
    // from the connection details, as in the auto-configuration: a test container gives its own (lesson 17-07).
    @Bean
    OllamaApi ollamaApi(
            OllamaConnectionDetails connection,
            @Value("${aurora.assistance.model.deadline}") Duration deadline,
            RestClient.Builder builder,
            ObjectProvider<ResponseErrorHandler> errors) {
        return ollamaApi(connection.getBaseUrl(), deadline, builder, errors);
    }

    static OllamaApi ollamaApi(
            String url, Duration deadline, RestClient.Builder builder, ObjectProvider<ResponseErrorHandler> errors) {
        JdkClientHttpRequestFactory requests = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(deadline).build());
        requests.setReadTimeout(deadline);
        OllamaApi.Builder api = OllamaApi.builder().baseUrl(url).restClientBuilder(builder.requestFactory(requests));
        errors.ifAvailable(api::responseErrorHandler);
        return api.build();
    }

    // The retry of Spring AI, with spring.ai.retry, except after a call past its deadline: a model that held a call
    // holds the next one, and the retry would double the wait. A model out of reach is still asked again.
    @Bean
    RetryTemplate retryTemplate(SpringAiRetryProperties retry) {
        return new RetryTemplate(RetryPolicy.builder()
                .maxRetries(retry.getMaxAttempts())
                .includes(TransientAiException.class, ResourceAccessException.class)
                .predicate(failure -> !pastTheDeadline(failure))
                .delay(retry.getBackoff().getInitialInterval())
                .multiplier(retry.getBackoff().getMultiplier())
                .maxDelay(retry.getBackoff().getMaxInterval())
                .build());
    }

    static boolean pastTheDeadline(Throwable failure) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof HttpTimeoutException) {
                return true;
            }
        }
        return false;
    }

    // The standby model, on aurora.assistance.model.standby.url, with the same deadline: every ChatModel the assistance
    // uses is the Ollama one, and it becomes a StandbyChatModel. With no standby url, the model stays as it was.
    // Static,
    // because it runs before the other beans of this class.
    @Bean
    @ConditionalOnExpression("!'${aurora.assistance.model.standby.url:}'.isBlank()")
    static BeanPostProcessor standbyModel(
            Environment environment,
            ObjectProvider<RestClient.Builder> builders,
            ObjectProvider<ResponseErrorHandler> errors,
            ObjectProvider<ToolCallingManager> tools,
            ObjectProvider<ObservationRegistry> observations,
            ObjectProvider<RetryTemplate> retry,
            ObjectProvider<Clock> clock) {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String name) {
                if (!(bean instanceof OllamaChatModel model)) {
                    return bean;
                }
                String url = environment.getRequiredProperty("aurora.assistance.model.standby.url");
                String standbyModel = environment.getRequiredProperty("aurora.assistance.model.standby.model");
                Duration deadline = environment.getRequiredProperty("aurora.assistance.model.deadline", Duration.class);
                OllamaChatModel standby = OllamaChatModel.builder()
                        .ollamaApi(ollamaApi(url, deadline, builders.getObject(), errors))
                        .options(OllamaChatOptions.builder().model(standbyModel).build())
                        .toolCallingManager(tools.getObject())
                        .observationRegistry(observations.getIfAvailable(() -> ObservationRegistry.NOOP))
                        .retryTemplate(retry.getObject())
                        .build();
                Duration away = environment.getRequiredProperty("aurora.assistance.model.standby.away", Duration.class);
                return new StandbyChatModel(model, standby, standbyModel, away, clock.getObject());
            }
        };
    }
}
