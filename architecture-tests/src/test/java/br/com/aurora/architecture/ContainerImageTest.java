package br.com.aurora.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * The image of an application of the Aurora (lesson 18-02): one Dockerfile for every module with an executable jar.
 * The runtime is a JRE pinned by its digest, the application runs as a user who is not root, and it cannot rewrite its
 * own code. The jar is the same bytes for the same commit, and the image carries the time of the commit, so the same
 * commit gives the same image.
 */
class ContainerImageTest {

    private static final Path ROOT = Path.of("..").toAbsolutePath().normalize();

    private static final Path DOCKERFILE = ROOT.resolve("docker/app.Dockerfile");

    // A Java runtime, not a JDK, by its digest: a tag can move under the same name, a digest cannot.
    private static final Pattern PINNED_JRE =
            Pattern.compile("eclipse-temurin:25[\\w.-]*-jre[\\w.-]*@sha256:[0-9a-f]{64}");

    // A user by number: Kubernetes can check runAsNonRoot only on a numeric user.
    private static final Pattern NUMERIC_USER = Pattern.compile("(\\d+)(:\\d+)?");

    @Test
    void everyStageStartsFromAJrePinnedByItsDigest() throws IOException {
        List<String> froms = instructions("FROM");

        assertThat(froms).isNotEmpty();
        for (String from : froms) {
            assertThat(PINNED_JRE.matcher(from).find()).as(from).isTrue();
        }
    }

    @Test
    void theApplicationRunsAsAUserWhoIsNotRoot() throws IOException {
        List<String> users = instructionsOfTheLastStage("USER");

        assertThat(users).as("a USER in the last stage").isNotEmpty();
        Matcher user = NUMERIC_USER.matcher(users.getLast());
        assertThat(user.matches()).as(users.getLast()).isTrue();
        assertThat(Integer.parseInt(user.group(1))).isNotZero();
    }

    @Test
    void theApplicationCannotRewriteItsOwnCode() throws IOException {
        // Copied with no --chown, the files belong to root, and the user of the application only reads them.
        assertThat(instructionsOfTheLastStage("COPY")).isNotEmpty().noneMatch(copy -> copy.contains("--chown"));
    }

    @Test
    void theJarsCarryAFixedTimeAndNotTheTimeOfTheBuild() throws IOException {
        Matcher timestamp = Pattern.compile("<project.build.outputTimestamp>([^<]+)</project.build.outputTimestamp>")
                .matcher(Files.readString(ROOT.resolve("pom.xml")));

        assertThat(timestamp.find())
                .as("project.build.outputTimestamp in the root pom")
                .isTrue();
        assertThat(timestamp.group(1)).matches("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}Z");
    }

    @Test
    void theImageCarriesTheTimeOfTheCommitAndNotTheTimeOfTheBuild() throws IOException {
        String script = Files.readString(ROOT.resolve("scripts/build-image.sh"));

        assertThat(script)
                .contains("-f docker/app.Dockerfile")
                .contains("--build-arg SOURCE_DATE_EPOCH=\"$(git log -1 --format=%ct)\"");
    }

    private static List<String> instructions(String keyword) throws IOException {
        return instructionsIn(Files.readAllLines(DOCKERFILE), keyword);
    }

    private static List<String> instructionsOfTheLastStage(String keyword) throws IOException {
        List<String> lines = Files.readAllLines(DOCKERFILE);
        int lastFrom = 0;
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).startsWith("FROM ")) {
                lastFrom = i;
            }
        }
        return instructionsIn(lines.subList(lastFrom, lines.size()), keyword);
    }

    private static List<String> instructionsIn(List<String> lines, String keyword) {
        return lines.stream()
                .filter(line -> line.startsWith(keyword + " "))
                .map(line -> line.substring(keyword.length() + 1).strip())
                .toList();
    }
}
