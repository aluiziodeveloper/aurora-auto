package br.com.aurora.knowledge.adapters.springai;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.knowledge.adapters.classpath.ClasspathCorpus;
import br.com.aurora.shared.domain.PersonalDataMask;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;

/** The ETL on the corpus that goes in the jar. */
class ShippedPassagesTest {

    private static List<Document> documents = List.of();

    @BeforeAll
    static void read() {
        documents = CorpusDocuments.of(ClasspathCorpus.manifest(), ClasspathCorpus.files());
    }

    private static Document section(String documentId, String section) {
        return documents.stream()
                .filter(document -> documentId.equals(document.getMetadata().get("document_id")))
                .filter(document -> section.equals(document.getMetadata().get("section")))
                .findFirst()
                .orElseThrow();
    }

    @Test
    void anArticleIsAPassageWithItsDocumentPageAndSource() {
        Document article43 = section("circular-susep-621-2021", "Art. 43");

        assertThat(article43.getText()).startsWith("Art. 43. Deverá ser estabelecido prazo para a liquidação");
        assertThat(article43.getMetadata())
                .containsEntry("publisher", "SUSEP")
                .containsEntry("version", "versão compilada publicada pela SUSEP")
                .containsEntry("page", 8)
                .containsEntry("source", "https://www2.susep.gov.br/safe/scripts/bnweb/bnmapi.exe?router=upload/29524");
    }

    @Test
    void aClauseOfTheConditionsIsAPassage() {
        Document clause15 = section("aurora-condicoes-gerais-auto", "Cláusula 15. Perda total e indenização integral");

        assertThat(clause15.getText()).contains("atinge 75% do valor de referência");
        assertThat(clause15.getMetadata()).doesNotContainKeys("page", "source");
    }

    @Test
    void everyPassageOfTheCorpusIsReadByEveryone() {
        assertThat(documents.stream()
                        .map(document -> String.valueOf(document.getMetadata().get("reader")))
                        .distinct())
                .containsExactly("public");
    }

    @Test
    void everyPassageSaysFromWhenItsDocumentApplies() {
        // Clause 17 follows Circular 621 (30 days to pay); Resolution 496 splits 30 to settle and 30 to pay, only for
        // contracts formed or renewed from its art. 50 date. Which one answers depends on the date (D58).
        assertThat(section("aurora-condicoes-gerais-auto", "Cláusula 17. Documentos e prazo de pagamento")
                        .getMetadata())
                .containsEntry("applies_from", "2026-01-01");
        assertThat(section("circular-susep-621-2021", "Art. 43").getMetadata())
                .containsEntry("applies_from", "2021-03-01");
        assertThat(section("resolucao-cnsp-496-2026", "Art. 29").getMetadata())
                .containsEntry("applies_from", "2027-01-05");
    }

    @Test
    void theCorpusHasNothingTheIndexWouldRedact() {
        // The index redacts every passage (RN04). On the corpus it changes nothing: a passage it would change is
        // personal data that came in, or a number of a regulation read as one, and both need someone to look.
        assertThat(documents)
                .allSatisfy(document -> assertThat(PersonalDataMask.redact(String.valueOf(document.getText())))
                        .as(String.valueOf(document.getMetadata().get("section")))
                        .isEqualTo(document.getText()));
    }

    @Test
    void everyArticleOfARegulationIsAPassageInOrder() {
        for (String regulation :
                List.of("circular-susep-639-2021", "circular-susep-621-2021", "resolucao-cnsp-496-2026")) {
            List<String> articles = documents.stream()
                    .filter(document -> regulation.equals(document.getMetadata().get("document_id")))
                    .map(document -> String.valueOf(document.getMetadata().get("section")))
                    .filter(section -> !"preâmbulo".equals(section))
                    // A list of definitions is one passage per definition: "Art. 4, I", "Art. 4, II" (lesson 09-10).
                    .map(section -> section.split(", ")[0])
                    .distinct()
                    .toList();

            assertThat(articles)
                    .as(regulation)
                    .isEqualTo(IntStream.rangeClosed(1, articles.size())
                            .mapToObj(number -> "Art. " + number)
                            .toList());
        }
    }

    @Test
    void everyListOfDefinitionsIsOnePassagePerDefinition() {
        // The only three lists of the corpus: "define-se:" in two regulations, and the clause of definitions.
        assertThat(definitions("resolucao-cnsp-496-2026", "Art. 4")).isEqualTo(38);
        assertThat(definitions("circular-susep-621-2021", "Art. 2")).isEqualTo(3);
        assertThat(definitions("aurora-condicoes-gerais-auto", "Cláusula 2. Definições"))
                .isEqualTo(15);
    }

    private static long definitions(String documentId, String section) {
        return documents.stream()
                .filter(document -> documentId.equals(document.getMetadata().get("document_id")))
                .filter(document ->
                        String.valueOf(document.getMetadata().get("section")).startsWith(section + ", "))
                .count();
    }

    @Test
    void theLigaturesOfTheResolutionAreRead() {
        // Spring AI 2.1.0 PagePdfDocumentReader reads this line as "XIX - limite máximo   de  garanta:" (lesson 09-05).
        assertThat(section("resolucao-cnsp-496-2026", "Art. 4, XIX").getText())
                .startsWith("Art. 4º Para fins desta Resolução, define-se:\n"
                        + "XIX - limite máximo de garantia: valor máximo de responsabilidade assumido pela seguradora");
    }

    @Test
    void everyPassageHasItsOwnStableId() {
        List<String> again = CorpusDocuments.of(ClasspathCorpus.manifest(), ClasspathCorpus.files()).stream()
                .map(Document::getId)
                .toList();

        assertThat(documents)
                .extracting(Document::getId)
                .doesNotHaveDuplicates()
                .isEqualTo(again);
    }
}
