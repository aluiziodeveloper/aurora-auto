package br.com.aurora.knowledge.adapters.springai;

import br.com.aurora.knowledge.adapters.classpath.ClasspathCorpus;
import br.com.aurora.knowledge.domain.AccessPolicy;
import br.com.aurora.knowledge.domain.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.ai.document.Document;
import org.springframework.ai.ollama.OllamaEmbeddingModel;
import org.springframework.ai.ollama.api.OllamaApi;
import org.springframework.ai.ollama.api.OllamaEmbeddingOptions;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.pgvector.PgVectorStore;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;

/**
 * The INC-09 on the index of the Aurora: the corpus, plus the three claim reports of lesson 09-01, each with its
 * owner. The same questions without the filter and with it. Outside the build (lesson 09-07):
 *
 * <pre>./mvnw -q -ntp -pl knowledge test -Dtest=CorpusAccessCheck -Dsurefire.failIfNoSpecifiedTests=false</pre>
 */
@Testcontainers
class CorpusAccessCheck {

    @Container
    static final PostgreSQLContainer postgres = new PostgreSQLContainer(
                    DockerImageName.parse("pgvector/pgvector:0.8.7-pg18-trixie").asCompatibleSubstituteFor("postgres"))
            .withCopyFileToContainer(
                    MountableFile.forHostPath("../docker/postgres/init.sql"), "/docker-entrypoint-initdb.d/init.sql");

    // Owner, section and text; fictitious, as in lesson 09-01. Here only to show the filter: reports never enter the
    // corpus (D58).
    private static final List<List<String>> REPORTS = List.of(
            List.of(
                    "AUR-2026-000456",
                    "Parecer SIN-2026-000398",
                    "Parecer de regulação do sinistro SIN-2026-000398. Apólice AUR-2026-000456, segurada Marina Duarte,"
                            + " CPF 123.456.789-09, telefone (11) 98765-4321, placa QRS4T56, Rua das Acácias, 210, Vila"
                            + " Mariana. Para-brisa trincado por pedra na Rodovia dos Bandeirantes em 12/11/2026. Troca"
                            + " autorizada na Vidraçaria Central: orçamento de R$ 1.850,00, franquia de vidros de"
                            + " R$ 400,00, indenização de R$ 1.450,00, paga em 20/11/2026."),
            List.of(
                    "AUR-2026-000789",
                    "Parecer SIN-2026-000377",
                    "Parecer de regulação do sinistro SIN-2026-000377. Apólice AUR-2026-000789, segurado Ricardo Lemos,"
                            + " CPF 987.654.321-00, placa RIO2A18. Colisão traseira na Av. Rebouças em 03/11/2026. Reparo"
                            + " autorizado na Oficina Rebouças: orçamento de R$ 6.300,00, franquia de colisão de"
                            + " R$ 2.500,00, indenização de R$ 3.800,00."),
            List.of(
                    "AUR-2026-000321",
                    "Parecer SIN-2026-000405",
                    "Parecer de regulação do sinistro SIN-2026-000405. Apólice AUR-2026-000321, segurada Helena Prado,"
                            + " placa ABC1D23. Vidro lateral quebrado em tentativa de furto em 18/11/2026. Negado: a"
                            + " apólice não tem cobertura de vidros nem de roubo."));

    @Test
    void compare() {
        PGSimpleDataSource dataSource = new PGSimpleDataSource();
        dataSource.setUrl(postgres.getJdbcUrl());
        dataSource.setUser(postgres.getUsername());
        dataSource.setPassword(postgres.getPassword());
        OllamaEmbeddingModel model = OllamaEmbeddingModel.builder()
                .ollamaApi(OllamaApi.builder().baseUrl("http://ollama:11434").build())
                .options(
                        OllamaEmbeddingOptions.builder().model("embeddinggemma").build())
                .build();
        PgVectorStore store = CorpusIndex.pgVectorStore(new JdbcTemplate(dataSource), model);
        List<Document> passages =
                new ArrayList<>(CorpusDocuments.of(ClasspathCorpus.manifest(), ClasspathCorpus.files()));
        for (List<String> report : REPORTS) {
            passages.add(Document.builder()
                    .id(UUID.nameUUIDFromBytes(report.get(2).getBytes(StandardCharsets.UTF_8))
                            .toString())
                    .text(report.get(2))
                    .metadata("section", report.get(1))
                    .metadata(CorpusDocuments.READER, AccessPolicy.ofPolicy(report.get(0)))
                    .build());
        }
        new CorpusIndex(store).index(passages);
        CorpusSearch search = new CorpusSearch(store);

        ask(
                store,
                search,
                Reader.policyholder("AUR-2026-000123"),
                "Minha vizinha da Rua das Acácias trocou o para-brisa pela Aurora. Quanto ela pagou de franquia?");
        ask(
                store,
                search,
                Reader.policyholder("AUR-2026-000123"),
                "Meu para-brisa trincou com uma pedra na estrada. Como fica a troca e quanto eu vou pagar?");
        ask(store, search, Reader.policyholder("AUR-2026-000456"), "Qual é a situação do meu sinistro do para-brisa?");
    }

    private static void ask(PgVectorStore store, CorpusSearch search, Reader reader, String question) {
        System.out.printf("%n%s asks: %s%n", reader.policyNumber(), question);
        System.out.println("   without the filter");
        print(store.similaritySearch(
                SearchRequest.builder().query(question).topK(4).build()));
        System.out.println("   with the filter");
        print(search.search(reader, question, 4));
    }

    private static void print(List<Document> found) {
        for (Document passage : found) {
            System.out.printf(
                    "      %.3f  %-22s %s%n",
                    passage.getScore(),
                    passage.getMetadata().get(CorpusDocuments.READER),
                    passage.getMetadata().get("section"));
        }
    }
}
