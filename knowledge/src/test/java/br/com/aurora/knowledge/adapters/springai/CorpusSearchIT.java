package br.com.aurora.knowledge.adapters.springai;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.knowledge.domain.AccessPolicy;
import br.com.aurora.knowledge.domain.Reader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.pgvector.PgVectorStore;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;

/** RN03 on a real PostgreSQL with pgvector: one clause everyone reads, and claim reports of two policyholders. */
@Testcontainers
class CorpusSearchIT {

    @Container
    static final PostgreSQLContainer postgres = new PostgreSQLContainer(
                    DockerImageName.parse("pgvector/pgvector:0.8.7-pg18-trixie").asCompatibleSubstituteFor("postgres"))
            .withCopyFileToContainer(
                    MountableFile.forHostPath("../docker/postgres/init.sql"), "/docker-entrypoint-initdb.d/init.sql");

    private static final String MARINA = "AUR-2026-000456";
    private static final String RICARDO = "AUR-2026-000789";
    private static final String QUESTION = "Quanto a vizinha pagou de franquia do para-brisa?";

    private CorpusSearch search;

    @BeforeEach
    void index() {
        PGSimpleDataSource dataSource = new PGSimpleDataSource();
        dataSource.setUrl(postgres.getJdbcUrl());
        dataSource.setUser(postgres.getUsername());
        dataSource.setPassword(postgres.getPassword());
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("DROP SCHEMA IF EXISTS knowledge CASCADE");
        PgVectorStore store = CorpusIndex.pgVectorStore(jdbc, new CorpusIndexIT.TextHashModel());
        store.add(List.of(
                passage("Cláusula 8. Vidros", AccessPolicy.PUBLIC),
                passage("Parecer do sinistro SIN-2026-000398", AccessPolicy.ofPolicy(MARINA)),
                passage("Parecer do sinistro SIN-2026-000377", AccessPolicy.ofPolicy(RICARDO)),
                // Indexed by someone who forgot to say who reads it.
                passage("Parecer do sinistro SIN-2026-000405", null)));
        search = new CorpusSearch(store);
    }

    private static Document passage(String section, @Nullable String reader) {
        Document.Builder passage = Document.builder()
                .id(UUID.nameUUIDFromBytes(section.getBytes(StandardCharsets.UTF_8))
                        .toString())
                .text(section + ": para-brisa, franquia de vidros")
                .metadata("section", section);
        if (reader != null) {
            passage.metadata(CorpusDocuments.READER, reader);
        }
        return passage.build();
    }

    private List<Object> sectionsFoundBy(Reader reader) {
        return search.search(reader, QUESTION, 10).stream()
                .map(passage -> passage.getMetadata().get("section"))
                .toList();
    }

    @Test
    void someoneNotIdentifiedFindsOnlyWhatIsPublic() {
        assertThat(sectionsFoundBy(Reader.anonymous())).containsExactly("Cláusula 8. Vidros");
    }

    @Test
    void aPolicyholderFindsTheirReportAndNotTheNeighbours() {
        assertThat(sectionsFoundBy(Reader.policyholder(MARINA)))
                .containsExactlyInAnyOrder("Cláusula 8. Vidros", "Parecer do sinistro SIN-2026-000398");
    }

    @Test
    void aPassageThatSaysNothingIsFoundByNobody() {
        assertThat(sectionsFoundBy(Reader.policyholder(MARINA))).doesNotContain("Parecer do sinistro SIN-2026-000405");
        assertThat(sectionsFoundBy(Reader.policyholder("AUR-2026-000321")))
                .doesNotContain("Parecer do sinistro SIN-2026-000405");
    }

    @Test
    void aQuoteInThePolicyNumberDoesNotOpenTheFilter() {
        Reader forged = Reader.policyholder(MARINA + "\" || $.reader == \"" + AccessPolicy.ofPolicy(RICARDO));

        assertThat(sectionsFoundBy(forged)).containsExactly("Cláusula 8. Vidros");
    }
}
