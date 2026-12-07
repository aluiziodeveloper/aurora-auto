package br.com.aurora.settings;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The environment does not give settings the configuration has with no default: each variable, with the key of the
 * configuration that asks for it, in the order of the configuration.
 */
public class MissingSettingsException extends IllegalStateException {

    private final Map<String, String> keysByVariable;

    public MissingSettingsException(Map<String, String> keysByVariable) {
        super("Missing settings: " + String.join(", ", keysByVariable.keySet()));
        this.keysByVariable = Collections.unmodifiableMap(new LinkedHashMap<>(keysByVariable));
    }

    public List<String> variables() {
        return List.copyOf(keysByVariable.keySet());
    }

    public Map<String, String> keysByVariable() {
        return keysByVariable;
    }
}
