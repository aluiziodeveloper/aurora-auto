package br.com.aurora.assistance.adapters.springai;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.core.io.Resource;

/**
 * The assistant's system prompt, from a versioned file in {@code prompts/}. The file is read once, at startup; the
 * date is filled in at each call, in Brasília time.
 */
public final class SystemPrompt {

    private static final ZoneId BRASILIA = ZoneId.of("America/Sao_Paulo");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final PromptTemplate template;
    private final Clock clock;

    public SystemPrompt(Resource resource, Clock clock) {
        if (!resource.exists()) {
            throw new IllegalArgumentException("no prompt at " + resource.getDescription());
        }
        try {
            this.template = new PromptTemplate(
                    resource.getContentAsString(StandardCharsets.UTF_8).strip());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        this.clock = clock;
    }

    public String render() {
        return template.render(
                Map.of("today", LocalDate.now(clock.withZone(BRASILIA)).format(DATE)));
    }
}
