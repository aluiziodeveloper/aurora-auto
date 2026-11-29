package br.com.aurora.inspection.adapters.springai;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.inspection.application.DamagePhoto;
import br.com.aurora.inspection.domain.DamageCause;
import br.com.aurora.inspection.domain.PreliminaryDamageReport;
import br.com.aurora.inspection.domain.Severity;
import br.com.aurora.inspection.domain.VehicleArea;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.content.Media;
import org.springframework.ai.converter.BeanOutputConverter;
import org.springframework.core.io.ClassPathResource;
import org.springframework.web.client.ResourceAccessException;

class ChatClientDamagePhotoReaderTest {

    private static final ClassPathResource PROMPT = new ClassPathResource("prompts/damage-photo-v1.st");
    private static final DamagePhoto PHOTO = new DamagePhoto(new byte[] {(byte) 0xFF, (byte) 0xD8, 1, 2}, "image/jpeg");

    private final List<Prompt> prompts = new ArrayList<>();

    private Optional<PreliminaryDamageReport> read(String answer) {
        return read((ChatModel) prompt -> {
            prompts.add(prompt);
            return new ChatResponse(List.of(new Generation(new AssistantMessage(answer))));
        });
    }

    private Optional<PreliminaryDamageReport> read(ChatModel model) {
        return new ChatClientDamagePhotoReader(ChatClient.builder(model), PROMPT).read(PHOTO);
    }

    @Test
    void turnsTheAnswerIntoAPreliminaryReport() {
        var report = read("""
                {"cause": "COLLISION", "areas": ["FRONT"], "severity": "MODERATE",
                 "description": "Capô e para-choque dianteiro amassados."}""");

        assertThat(report)
                .contains(new PreliminaryDamageReport(
                        DamageCause.COLLISION,
                        Set.of(VehicleArea.FRONT),
                        Severity.MODERATE,
                        "Capô e para-choque dianteiro amassados."));
    }

    @Test
    void sendsThePhotoAsMediaOfTheUserMessage() {
        read("""
                {"cause": "NONE", "areas": [], "severity": "NONE", "description": "Sem avaria visível."}""");

        Prompt prompt = prompts.getFirst();
        assertThat(prompt.getSystemMessage().getText()).startsWith("Você é o vistoriador da Aurora");
        Media media = prompt.getUserMessage().getMedia().getFirst();
        assertThat(media.getMimeType()).hasToString("image/jpeg");
        assertThat(media.getDataAsByteArray()).isEqualTo(PHOTO.content());
    }

    @Test
    void aContradictoryAnswerIsNoReport() {
        // No damage, and yet the wheels: the domain refuses it, and a person reads the photo.
        assertThat(read("""
                {"cause": "NONE", "areas": ["WHEELS"], "severity": "NONE", "description": "Sem avaria."}""")).isEmpty();
    }

    @Test
    void anAnswerThatIsNotJsonIsNoReport() {
        assertThat(read("A foto mostra um carro com a frente amassada.")).isEmpty();
    }

    @Test
    void aModelOutOfReachIsNoReport() {
        assertThat(read((ChatModel) prompt -> {
                    throw new ResourceAccessException("Connection refused");
                }))
                .isEmpty();
    }

    @Test
    void everyFieldIsRequiredInTheSchema() {
        // With an optional field, qwen3-vl:4b-instruct left the areas out of every photo (lesson 06-09).
        assertThat(new BeanOutputConverter<>(PhotoAssessment.class)
                        .getJsonSchemaMap()
                        .get("required"))
                .asInstanceOf(InstanceOfAssertFactories.LIST)
                .containsExactlyInAnyOrder("cause", "areas", "severity", "description");
    }
}
