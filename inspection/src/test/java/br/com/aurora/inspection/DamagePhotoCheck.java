package br.com.aurora.inspection;

import br.com.aurora.inspection.adapters.springai.ChatClientDamagePhotoReader;
import br.com.aurora.inspection.application.DamagePhoto;
import br.com.aurora.inspection.domain.PreliminaryDamageReport;
import br.com.aurora.inspection.domain.Severity;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.ai.ollama.api.OllamaApi;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Not part of the build (no Test suffix): it measures the photo reader on the Ollama of the Compose, against the 20
 * photos and the answer key of damage-photos (lesson 06-09). Run it by name:
 * {@code ./mvnw -q -ntp test -pl inspection -Dtest=DamagePhotoCheck -Dsurefire.failIfNoSpecifiedTests=false}.
 */
class DamagePhotoCheck {

    @Test
    void measure() throws IOException {
        OllamaChatModel ollama = OllamaChatModel.builder()
                .ollamaApi(OllamaApi.builder().baseUrl("http://ollama:11434").build())
                .options(OllamaChatOptions.builder()
                        .model("qwen3-vl:4b-instruct")
                        .temperature(0.0)
                        .seed(42)
                        .numThread(Integer.parseInt(System.getenv().getOrDefault("AURORA_OLLAMA_NUM_THREAD", "4")))
                        // A small model may repeat itself until the end of the context: a ceiling on the answer.
                        .numPredict(512)
                        .build())
                .build();
        List<Prompt> prompts = new ArrayList<>();
        ChatModel recording = new ChatModel() {
            @Override
            public ChatResponse call(Prompt prompt) {
                prompts.add(prompt);
                return ollama.call(prompt);
            }

            @Override
            public ChatOptions getOptions() {
                return ollama.getOptions();
            }
        };
        // The prompt of the back office; another one with -Daurora.inspection.damage-photo-prompt=classpath:prompts/….
        String prompt =
                System.getProperty("aurora.inspection.damage-photo-prompt", "classpath:prompts/damage-photo-v1.st");
        var reader = new ChatClientDamagePhotoReader(
                ChatClient.builder(recording), new ClassPathResource(prompt.substring("classpath:".length())));

        // Loads the model with a gray image out of the answer key: Ollama reuses a photo it has already seen while the
        // model stays loaded, and the second reading of the same photo comes fast and misleads.
        long start = System.nanoTime();
        reader.read(new DamagePhoto(grayImage(), "image/jpeg"));
        System.out.printf("load and a gray image: %.1f s%n", (System.nanoTime() - start) / 1e9);

        JsonNode key = JsonMapper.builder()
                .build()
                .readTree(new ClassPathResource("damage-photos/answer-key.json").getInputStream());
        int cause = 0;
        int area = 0;
        int severity = 0;
        int all = 0;
        int none = 0;
        int exact = 0;
        long total = 0;
        for (JsonNode expected : key) {
            String id = expected.get("id").asString();
            byte[] bytes = new ClassPathResource("damage-photos/" + id + ".jpg").getContentAsByteArray();
            long photoStart = System.nanoTime();
            Optional<PreliminaryDamageReport> read = reader.read(new DamagePhoto(bytes, "image/jpeg"));
            long ms = (System.nanoTime() - photoStart) / 1_000_000;
            total += ms;
            String want = "%s/%s/%s"
                    .formatted(
                            expected.get("cause").asString(),
                            expected.get("mainArea").asString(),
                            expected.get("severity").asString());
            if (read.isEmpty()) {
                none++;
                System.out.printf("%s %6d ms  %-30s NO REPORT%n", id, ms, want);
                continue;
            }
            PreliminaryDamageReport report = read.get();
            List<String> accepted = new ArrayList<>();
            expected.get("areas").forEach(a -> accepted.add(a.asString()));
            boolean causeOk = report.cause().name().equals(expected.get("cause").asString());
            // The right area: one of the areas the answer key accepts; with no damage, none.
            boolean areaOk = accepted.isEmpty()
                    ? report.areas().isEmpty()
                    : report.areas().stream().anyMatch(a -> accepted.contains(a.name()));
            // The severity within one step of the answer key, as in the P8 prototype.
            boolean severityOk = Math.abs(report.severity().ordinal()
                            - Severity.valueOf(expected.get("severity").asString())
                                    .ordinal())
                    <= 1;
            cause += causeOk ? 1 : 0;
            area += areaOk ? 1 : 0;
            severity += severityOk ? 1 : 0;
            all += causeOk && areaOk && severityOk ? 1 : 0;
            // Stricter: no area the answer key does not accept, as an inspector would read the report.
            List<String> extra = report.areas().stream()
                    .map(Enum::name)
                    .filter(a -> !accepted.contains(a))
                    .toList();
            exact += extra.isEmpty() ? 1 : 0;
            System.out.printf(
                    "%s %6d ms  %-30s %s/%s/%s  %s%s%n  %s%n",
                    id,
                    ms,
                    want,
                    report.cause(),
                    report.areas(),
                    report.severity(),
                    causeOk && areaOk && severityOk ? "right" : "WRONG",
                    extra.isEmpty() ? "" : ", more areas " + extra,
                    report.description());
        }
        System.out.printf(
                "%s, %d photos: cause %d, area %d, severity %d, all right %d, no area more %d, no report %d;"
                        + " %.1f s a photo on average%n",
                prompt, key.size(), cause, area, severity, all, exact, none, total / 1000.0 / key.size());
        Prompt first = prompts.getFirst();
        if (first.getOptions() instanceof OllamaChatOptions options) {
            System.out.printf("--- the format sent to Ollama%n%s%n", options.getFormat());
        }
    }

    private static byte[] grayImage() throws IOException {
        var image = new BufferedImage(960, 640, BufferedImage.TYPE_INT_RGB);
        var graphics = image.createGraphics();
        graphics.setColor(Color.GRAY);
        graphics.fillRect(0, 0, 960, 640);
        graphics.dispose();
        var out = new ByteArrayOutputStream();
        ImageIO.write(image, "jpg", out);
        return out.toByteArray();
    }
}
