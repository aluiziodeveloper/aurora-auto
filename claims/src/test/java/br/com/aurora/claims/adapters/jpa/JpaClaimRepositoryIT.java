package br.com.aurora.claims.adapters.jpa;

import br.com.aurora.claims.application.ClaimRepository;
import br.com.aurora.claims.application.ClaimRepositoryContract;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * The contract of the port against PostgreSQL. The schema comes from the Flyway migration, and Hibernate only checks
 * that the entity matches it. Each call of the repository is its own transaction, as in production: a refused save
 * does not take the next query down with it.
 */
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=validate")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Testcontainers
class JpaClaimRepositoryIT extends ClaimRepositoryContract {

    // The same image as the postgres service in compose.yaml.
    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer(
            DockerImageName.parse("pgvector/pgvector:0.8.7-pg18-trixie").asCompatibleSubstituteFor("postgres"));

    @Autowired
    ClaimJpaRepository rows;

    @Override
    protected ClaimRepository repository() {
        rows.deleteAll();
        return new JpaClaimRepository(rows);
    }
}
