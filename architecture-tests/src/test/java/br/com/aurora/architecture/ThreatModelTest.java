package br.com.aurora.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * The threat model of the Aurora (lesson 13-03) is a document, and a document goes stale in silence. These rules keep
 * it honest: every threat has a category, a decision and a lesson that owns it, and every check it names is a class
 * of this repository. A threat with no check yet can only be one to fix.
 */
class ThreatModelTest {

    // Maven runs the tests of a module in its own folder.
    private static final Path REPOSITORY = Path.of("..").toAbsolutePath().normalize();
    private static final Path THREAT_MODEL = REPOSITORY.resolve("docs/threat-model.md");

    private static final Set<String> DECISIONS = Set.of("fix", "accept", "remove");
    private static final String PENDING = "pending";
    private static final Pattern CATEGORY = Pattern.compile("[STRIDE]|LLM(0[1-9]|10):2026");
    private static final Pattern LESSON = Pattern.compile("\\d{2}(-\\d{2})?");
    private static final Pattern CLASS = Pattern.compile("`([A-Z]\\w*)`");

    /** A row of the table: | ID | Element | Categories | Threat | Evidence | Decision | Owner | Check |. */
    record Threat(String id, List<String> categories, String decision, List<String> owners, String check) {}

    @Test
    void theThreatsAreNumberedInOrder() throws IOException {
        List<String> ids = threats().stream().map(Threat::id).toList();

        assertThat(ids).isNotEmpty();
        for (int i = 0; i < ids.size(); i++) {
            assertThat(ids.get(i)).isEqualTo("T%02d".formatted(i + 1));
        }
    }

    @Test
    void everyThreatHasACategoryOfStrideOrOfTheOwaspTop10() throws IOException {
        for (Threat threat : threats()) {
            assertThat(threat.categories())
                    .as(threat.id())
                    .isNotEmpty()
                    .allMatch(c -> CATEGORY.matcher(c).matches());
        }
    }

    @Test
    void everyThreatHasADecisionAndALessonThatOwnsIt() throws IOException {
        for (Threat threat : threats()) {
            assertThat(threat.decision()).as(threat.id()).isIn(DECISIONS);
            assertThat(threat.owners())
                    .as(threat.id())
                    .isNotEmpty()
                    .allMatch(o -> LESSON.matcher(o).matches());
        }
    }

    @Test
    void aThreatWithNoCheckYetIsOneToFix() throws IOException {
        for (Threat threat : threats()) {
            if (threat.check().equals(PENDING)) {
                assertThat(threat.decision()).as(threat.id()).isEqualTo("fix");
            } else {
                assertThat(classesNamedIn(threat.check())).as(threat.id()).isNotEmpty();
            }
        }
    }

    @Test
    void everyCheckIsAClassOfTheRepository() throws IOException {
        Set<String> classes = classesOfTheRepository();

        for (Threat threat : threats()) {
            List<String> missing = classesNamedIn(threat.check()).stream()
                    .filter(name -> !classes.contains(name))
                    .toList();
            assertThat(missing).as("%s names no class", threat.id()).isEmpty();
        }
    }

    private static List<Threat> threats() throws IOException {
        List<String> lines = Files.readAllLines(THREAT_MODEL);
        int header = lines.indexOf("| ID | Element | Categories | Threat | Evidence | Decision | Owner | Check |");
        assertThat(header).as("the table of threats").isNotNegative();

        List<Threat> threats = new ArrayList<>();
        // The header, then the line of dashes, then one row per threat until the table ends.
        for (String line : lines.subList(header + 2, lines.size())) {
            if (!line.startsWith("|")) {
                break;
            }
            String[] cells = line.substring(1, line.length() - 1).split("\\|", -1);
            assertThat(cells).as(line).hasSize(8);
            threats.add(
                    new Threat(cells[0].strip(), list(cells[2]), cells[5].strip(), list(cells[6]), cells[7].strip()));
        }
        return threats;
    }

    private static List<String> list(String cell) {
        return Arrays.stream(cell.split(","))
                .map(String::strip)
                .filter(s -> !s.isEmpty())
                .toList();
    }

    private static List<String> classesNamedIn(String check) {
        List<String> names = new ArrayList<>();
        Matcher matcher = CLASS.matcher(check);
        while (matcher.find()) {
            names.add(matcher.group(1));
        }
        return names;
    }

    private static Set<String> classesOfTheRepository() throws IOException {
        try (Stream<Path> files = Files.walk(REPOSITORY)) {
            return files.filter(f -> f.toString().endsWith(".java"))
                    .filter(f -> !f.toString().contains("/target/"))
                    .map(f -> f.getFileName().toString().replace(".java", ""))
                    .collect(Collectors.toSet());
        }
    }
}
