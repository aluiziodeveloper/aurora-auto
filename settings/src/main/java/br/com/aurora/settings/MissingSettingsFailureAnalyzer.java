package br.com.aurora.settings;

import java.util.stream.Collectors;
import org.springframework.boot.diagnostics.AbstractFailureAnalyzer;
import org.springframework.boot.diagnostics.FailureAnalysis;

/** What Spring Boot prints when settings are missing: every variable, with the key of the configuration that asks it. */
public class MissingSettingsFailureAnalyzer extends AbstractFailureAnalyzer<MissingSettingsException> {

    @Override
    protected FailureAnalysis analyze(Throwable rootFailure, MissingSettingsException cause) {
        String list = cause.keysByVariable().entrySet().stream()
                .map(missing -> "\t" + missing.getKey() + "\t(" + missing.getValue() + ")")
                .collect(Collectors.joining("\n"));
        return new FailureAnalysis(
                "The environment does not give " + cause.variables().size() + " settings with no default:\n\n" + list,
                "Set each of them, not empty, in the environment of the application. They have no default on purpose: "
                        + "a default would be an address of the machine of a developer, or a secret anyone reads in "
                        + "the repository.",
                cause);
    }
}
