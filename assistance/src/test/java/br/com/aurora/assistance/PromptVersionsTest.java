package br.com.aurora.assistance;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

/**
 * Lesson 18-06: a version of a prompt, once in the main, is not edited. A change is a new file (v9), chosen by the
 * configuration and measured before (ADR 0005); the old one stays, for the rollback and for comparing. Each module
 * keeps prompts/prompts.sha256 next to its prompts, in the format of sha256sum: an edited version, or one with no line,
 * fails here. The assistance, the knowledge and the inspection are all in the classpath of these tests.
 */
class PromptVersionsTest {

    static final PathMatchingResourcePatternResolver CLASSPATH = new PathMatchingResourcePatternResolver();

    // The module of a resource: the folder before target/classes, or the jar.
    static String module(Resource resource) throws IOException {
        String url = resource.getURL().toString();
        int target = url.indexOf("/target/classes/");
        String before = target < 0 ? url.substring(0, url.indexOf("!/")) : url.substring(0, target);
        return before.substring(before.lastIndexOf('/') + 1);
    }

    // Each prompt as <module>/<file>, with the hash of its content.
    static Map<String, String> files() throws IOException, NoSuchAlgorithmException {
        Map<String, String> prompts = new TreeMap<>();
        for (Resource prompt : CLASSPATH.getResources("classpath*:prompts/*.st")) {
            try (InputStream content = prompt.getInputStream()) {
                prompts.put(
                        module(prompt) + "/" + prompt.getFilename(),
                        HexFormat.of()
                                .formatHex(MessageDigest.getInstance("SHA-256").digest(content.readAllBytes())));
            }
        }
        return prompts;
    }

    // The versions of each module: "<hash>  <file>" on each line of its prompts.sha256.
    static Map<String, String> versions() throws IOException {
        Map<String, String> prompts = new TreeMap<>();
        for (Resource versions : CLASSPATH.getResources("classpath*:prompts/prompts.sha256")) {
            String module = module(versions);
            try (InputStream file = versions.getInputStream()) {
                new String(file.readAllBytes(), StandardCharsets.UTF_8)
                        .lines()
                        .filter(line -> !line.isBlank())
                        .forEach(line -> prompts.put(module + "/" + line.substring(66), line.substring(0, 64)));
            }
        }
        return prompts;
    }

    // A failure prints the prompts as they are; "not found" is the version of the file, "not expected" the content now.
    @Test
    void noVersionOfAPromptIsEditedAndEachOneHasItsLine() throws Exception {
        Map<String, String> files = files();
        StringBuilder lines = new StringBuilder();
        files.forEach(
                (name, hash) -> lines.append(hash).append("  ").append(name).append('\n'));

        assertThat(files).as("the prompts as they are:%n%s", lines).hasSizeGreaterThan(16);
        assertThat(files).as("the prompts as they are:%n%s", lines).containsExactlyInAnyOrderEntriesOf(versions());
    }
}
