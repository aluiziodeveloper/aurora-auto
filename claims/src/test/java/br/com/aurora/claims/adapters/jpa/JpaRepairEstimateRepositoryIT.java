package br.com.aurora.claims.adapters.jpa;

import br.com.aurora.claims.application.RepairEstimateRepository;
import br.com.aurora.claims.application.RepairEstimateRepositoryContract;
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
 * The contract of the estimates against PostgreSQL (lesson 15-09). Until then they lived in memory, and a restart of
 * the back office took the adjuster's pending decisions with it.
 */
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=validate")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Testcontainers
class JpaRepairEstimateRepositoryIT extends RepairEstimateRepositoryContract {

    // The same image as the postgres service in compose.yaml.
    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer(
            DockerImageName.parse("pgvector/pgvector:0.8.7-pg18-trixie").asCompatibleSubstituteFor("postgres"));

    @Autowired
    RepairEstimateJpaRepository rows;

    @Override
    protected RepairEstimateRepository repository() {
        rows.deleteAll();
        return new JpaRepairEstimateRepository(rows);
    }
}
