package br.com.aurora.knowledge.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class PassagesTest {

    private static final CorpusDocument CIRCULAR = new CorpusDocument(
            "circular-susep-621-2021",
            "Circular SUSEP nº 621",
            "SUSEP",
            "compilada",
            LocalDate.of(2021, 3, 1),
            "susep/circular-susep-621-2021.pdf",
            null,
            LocalDate.of(2026, 12, 2),
            "a".repeat(64));

    private static final CorpusDocument CONDITIONS = new CorpusDocument(
            "aurora-condicoes-gerais-auto",
            "Condições gerais",
            "Aurora Auto",
            "2026.1",
            LocalDate.of(2026, 1, 1),
            "aurora/condicoes-gerais-auto-2026.1.md",
            null,
            LocalDate.of(2026, 12, 2),
            "b".repeat(64));

    // Two pages of a SUSEP circular, as PDFBox reads them: the header and the page number repeat on each page.
    private static final List<Page> PAGES = List.of(new Page(1, """
                    CIRCULAR SUSEP Nº 621, DE 12 DE FEVEREIRO DE 2021
                    Dispõe sobre os seguros de danos.
                    Art. 42. É vedada a inclusão de cláusula que fixe prazo máximo para a comunicação de
                    sinistro.
                    Art. 43. Deverá ser estabelecido prazo para a liquidação dos sinistros, limitado a trinta dias,
                    """), new Page(2, """
                    Continuação da Circular Susep nº 621, de 12 de fevereiro de 2021.
                    \s
                    2
                    contados a partir da entrega de todos os documentos básicos.
                    Franquias
                    Art. 44. A franquia será estabelecida nas condições contratuais.
                    """));

    @Test
    void aRegulationIsSplitAtEachArticle() {
        List<Passage> passages = Passages.byArticle(CIRCULAR, PAGES);

        assertThat(passages).extracting(Passage::section).containsExactly("preâmbulo", "Art. 42", "Art. 43", "Art. 44");
        assertThat(passages.get(1).text())
                .isEqualTo(
                        "Art. 42. É vedada a inclusão de cláusula que fixe prazo máximo para a comunicação de\nsinistro.");
    }

    @Test
    void anArticleCrossesThePageWithoutItsHeaderAndNumber() {
        Passage article43 = Passages.byArticle(CIRCULAR, PAGES).get(2);

        assertThat(article43.text())
                .isEqualTo(
                        "Art. 43. Deverá ser estabelecido prazo para a liquidação dos sinistros, limitado a trinta dias,\n"
                                + "contados a partir da entrega de todos os documentos básicos.");
        assertThat(article43.page()).isEqualTo(1);
    }

    @Test
    void aHeadingGoesWithTheArticleBelowIt() {
        Passage article44 = Passages.byArticle(CIRCULAR, PAGES).get(3);

        assertThat(article44.text())
                .isEqualTo("Franquias\nArt. 44. A franquia será estabelecida nas condições contratuais.");
        assertThat(article44.page()).isEqualTo(2);
    }

    @Test
    void aRevokedArticleIsStillAnArticleAndNotAHeading() {
        // The compiled Circular SUSEP 639 keeps the place of the articles 682/2022 revoked.
        List<Page> compiled = List.of(new Page(6, """
                Art. 17. Os planos deverão ser adaptados.
                Art. 18. (Revogado pela Circular Susep nº 682/2022)
                Art. 19. (Revogado pela Circular Susep nº 682/2022)
                Art. 20. Ficam revogadas as circulares anteriores.
                """));

        assertThat(Passages.byArticle(CIRCULAR, compiled))
                .extracting(Passage::section)
                .containsExactly("Art. 17", "Art. 18", "Art. 19", "Art. 20");
    }

    @Test
    void everyPassageCarriesItsDocumentAndVersion() {
        assertThat(Passages.byArticle(CIRCULAR, PAGES)).allSatisfy(passage -> {
            assertThat(passage.documentId()).isEqualTo("circular-susep-621-2021");
            assertThat(passage.version()).isEqualTo("compilada");
        });
    }

    @Test
    void theConditionsAreSplitAtEachClause() {
        String markdown = """
                # Condições gerais

                Versão 2026.1.

                ## Cláusula 12. Aviso do sinistro

                12.1. O segurado deve avisar o sinistro.

                12.2. Estas condições não fixam prazo máximo para o aviso.

                ## Cláusula 15. Perda total e indenização integral

                15.1. O sinistro é de perda total quando o reparo atinge 75% do valor de referência.
                """;

        List<Passage> passages = Passages.byClause(CONDITIONS, markdown);

        assertThat(passages)
                .extracting(Passage::section)
                .containsExactly(
                        "preâmbulo",
                        "Cláusula 12. Aviso do sinistro",
                        "Cláusula 15. Perda total e indenização integral");
        assertThat(passages.get(1).text())
                .isEqualTo("## Cláusula 12. Aviso do sinistro\n\n12.1. O segurado deve avisar o sinistro.\n\n"
                        + "12.2. Estas condições não fixam prazo máximo para o aviso.");
        assertThat(passages.get(1).page()).isNull();
    }

    @Test
    void aListOfDefinitionsIsOnePassagePerDefinition() {
        // "O que é limite máximo de garantia?" is close to one definition, not to a list of thirty-eight (lesson
        // 09-10).
        List<Page> definitions = List.of(new Page(2, """
                CAPÍTULO I
                DEFINIÇÕES
                Art. 4º Para fins desta Resolução, define-se:
                I - apólice: documento emitido pela seguradora quando da aceitação da proposta que contém os
                elementos essenciais do contrato de seguro;
                II - beneficiário: pessoa natural ou jurídica a quem será devida a indenização em caso de sinistro;
                Art. 5º O contrato de seguro de danos tem por objetivo garantir interesse legítimo.
                """));

        List<Passage> passages = Passages.byArticle(CIRCULAR, definitions);

        assertThat(passages).extracting(Passage::section).containsExactly("Art. 4, I", "Art. 4, II", "Art. 5");
        assertThat(passages.getFirst().text())
                .isEqualTo("Art. 4º Para fins desta Resolução, define-se:\n"
                        + "I - apólice: documento emitido pela seguradora quando da aceitação da proposta que contém os\n"
                        + "elementos essenciais do contrato de seguro;");
        assertThat(passages.get(1).page()).isEqualTo(2);
    }

    @Test
    void theDefinitionsOfTheConditionsAreOnePassageEach() {
        String markdown = """
                ## Cláusula 2. Definições

                2.6. **Franquia**: a parte do prejuízo que fica com o segurado.

                2.13. **Regulação**: a análise do sinistro pela Aurora.

                ## Cláusula 3. Vigência

                3.1. O seguro vale das 24 horas da data de início.
                """;

        List<Passage> passages = Passages.byClause(CONDITIONS, markdown);

        assertThat(passages)
                .extracting(Passage::section)
                .containsExactly("Cláusula 2. Definições, 2.6", "Cláusula 2. Definições, 2.13", "Cláusula 3. Vigência");
        assertThat(passages.get(1).text())
                .isEqualTo("## Cláusula 2. Definições\n2.13. **Regulação**: a análise do sinistro pela Aurora.");
    }
}
