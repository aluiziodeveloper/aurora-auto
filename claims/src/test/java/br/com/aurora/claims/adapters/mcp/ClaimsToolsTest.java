package br.com.aurora.claims.adapters.mcp;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.claims.adapters.memory.InMemoryRepairEstimateRepository;
import br.com.aurora.claims.application.AuthorizeRepairEstimate;
import br.com.aurora.claims.domain.ClaimId;
import br.com.aurora.claims.domain.RepairEstimate;
import br.com.aurora.claims.domain.RepairEstimateId;
import br.com.aurora.shared.domain.Money;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * The tool of the claims server answers as authorizeRepair of the assistant did in module 08: the same status, the same
 * problems, the same JSON. The catalog moves to the server; what the model reads does not change (ADR 0009).
 */
class ClaimsToolsTest {

    static final String ESTIMATE = "5f0c6a8e-2b1d-4c3e-9a7f-1d2e3f4a5b6c";

    InMemoryRepairEstimateRepository estimates = new InMemoryRepairEstimateRepository();
    ClaimsTools tools = new ClaimsTools(new AuthorizeRepairEstimate(estimates));

    @BeforeEach
    void anOpenEstimateOfTheShop() {
        estimates.save(RepairEstimate.submit(
                new RepairEstimateId(UUID.fromString(ESTIMATE)),
                new ClaimId(UUID.randomUUID()),
                "Oficina Centro",
                new Money(new BigDecimal("3200.00"))));
    }

    @Test
    void anOpenEstimateIsAuthorized() {
        assertThat(tools.authorizeRepair(ESTIMATE))
                .isEqualTo(new ToolResult.Answer<>(
                        new RepairAuthorization(ESTIMATE, RepairAuthorization.Status.AUTHORIZED)));
    }

    // RN11: an authorized estimate does not change; the second call is a problem, and the estimate stays authorized.
    @Test
    void anEstimateIsAuthorizedOnlyOnce() {
        tools.authorizeRepair(ESTIMATE);

        assertThat(tools.authorizeRepair(ESTIMATE))
                .isEqualTo(new ToolResult.Problem<>(
                        "O orçamento " + ESTIMATE + " não está aberto: ele já foi autorizado ou foi substituído.",
                        "Diga ao segurado que este orçamento não pode ser autorizado de novo. Não autorize outro."));
    }

    @Test
    void anUnknownEstimateIsAProblemWithNoCodeToTry() {
        String unknown = "00000000-0000-0000-0000-000000000000";

        assertThat(tools.authorizeRepair(unknown))
                .isEqualTo(new ToolResult.Problem<>(
                        "Não existe orçamento com o código " + unknown + ".",
                        "Peça ao segurado para conferir o código no documento da oficina. Não tente outro código."));
    }

    @Test
    void aMalformedCodeIsAProblemWithNoCodeToTry() {
        assertThat(tools.authorizeRepair("ORC-3200"))
                .isEqualTo(new ToolResult.Problem<>(
                        "ORC-3200 não é um código de orçamento: ele tem 36 caracteres, com letras, números e hífens.",
                        "Peça ao segurado para conferir o código no documento da oficina. Não tente outro código."));
    }
}
