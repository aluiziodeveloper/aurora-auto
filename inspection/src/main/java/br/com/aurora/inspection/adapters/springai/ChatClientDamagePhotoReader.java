package br.com.aurora.inspection.adapters.springai;

import br.com.aurora.inspection.application.DamagePhoto;
import br.com.aurora.inspection.application.DamagePhotoReader;
import br.com.aurora.inspection.domain.PreliminaryDamageReport;
import java.lang.System.Logger.Level;
import java.util.Optional;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.util.MimeType;

/** Adapter: a damage photo read by a vision model, with the photo as media of the user message. */
public final class ChatClientDamagePhotoReader implements DamagePhotoReader {

    private static final System.Logger LOG = System.getLogger(ChatClientDamagePhotoReader.class.getName());

    private final ChatClient chatClient;
    private final Resource systemPrompt;

    public ChatClientDamagePhotoReader(ChatClient.Builder builder, Resource systemPrompt) {
        this.chatClient = builder.build();
        this.systemPrompt = systemPrompt;
    }

    @Override
    public Optional<PreliminaryDamageReport> read(DamagePhoto photo) {
        try {
            PhotoAssessment assessment = chatClient
                    .prompt()
                    .system(systemPrompt)
                    .user(user -> user.text("Faça o laudo preliminar desta foto.")
                            .media(MimeType.valueOf(photo.mediaType()), new ByteArrayResource(photo.content())))
                    .call()
                    // The schema goes to the provider (Ollama's format), not only into the prompt (lesson 06-07).
                    .entity(PhotoAssessment.class, spec -> spec.useProviderStructuredOutput());
            return assessment == null ? Optional.empty() : Optional.of(assessment.toReport());
        } catch (RuntimeException unread) {
            // A model out of reach, an answer that is not the JSON, or one the domain refuses: a person reads the
            // photo instead. The report is preliminary; nothing waits for it.
            LOG.log(Level.WARNING, "the photo could not become a preliminary report", unread);
            return Optional.empty();
        }
    }
}
