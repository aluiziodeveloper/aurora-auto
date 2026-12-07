package br.com.aurora.settings;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.OriginTrackedMapPropertySource;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.PropertySource;

/**
 * Before the application starts, every placeholder with no default in its configuration files, as in
 * {@code issuer: ${AURORA_AUTH_ISSUER}}, must have a value in the environment, and not an empty one. Without this
 * check, the application stops at the first bean that reads one, naming only that one, or, where Spring Boot binds the
 * placeholder as its own text, does not stop at all (lesson 11-07). It runs after the configuration files are read,
 * the profile ones included.
 */
public class RequiredSettings implements EnvironmentPostProcessor, Ordered {

    // ${NAME}, with no ':' and so no default.
    private static final Pattern NO_DEFAULT = Pattern.compile("\\$\\{([^}:]+)}");

    // The source Spring Boot puts first, a view of all the others: what wins is looked for in the others.
    private static final String ALL_THE_SOURCES = "configurationProperties";

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        Map<String, String> missing = new LinkedHashMap<>();
        for (PropertySource<?> source : environment.getPropertySources()) {
            if (!(source instanceof OriginTrackedMapPropertySource file)) {
                continue;
            }
            for (String key : file.getPropertyNames()) {
                // A key given in a source that comes first, such as the command line or the environment, wins.
                if (winner(environment, key) != file || !(file.getProperty(key) instanceof CharSequence value)) {
                    continue;
                }
                Matcher placeholder = NO_DEFAULT.matcher(value);
                while (placeholder.find()) {
                    String variable = placeholder.group(1);
                    if (isBlank(valueOf(environment, variable))) {
                        missing.putIfAbsent(variable, key);
                    }
                }
            }
        }
        if (!missing.isEmpty()) {
            throw new MissingSettingsException(missing);
        }
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }

    private static @Nullable PropertySource<?> winner(ConfigurableEnvironment environment, String key) {
        for (PropertySource<?> source : environment.getPropertySources()) {
            if (!ALL_THE_SOURCES.equals(source.getName()) && source.containsProperty(key)) {
                return source;
            }
        }
        return null;
    }

    private static @Nullable String valueOf(ConfigurableEnvironment environment, String variable) {
        try {
            return environment.getProperty(variable);
        } catch (IllegalArgumentException unresolvable) {
            return null;
        }
    }

    private static boolean isBlank(@Nullable String value) {
        return value == null || value.isBlank();
    }
}
