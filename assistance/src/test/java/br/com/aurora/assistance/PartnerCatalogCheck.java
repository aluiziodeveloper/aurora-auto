package br.com.aurora.assistance;

import br.com.aurora.assistance.adapters.partners.PartnerToolCatalog;
import br.com.aurora.assistance.application.RepairShop;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.mcp.modern.client.SyncModernMcpConnection;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/**
 * Not part of the build: the accreditation of the partners of the compose (lesson 14-08; RN15, T14). Started with
 * --profile partners, Oficina Centro and Guincho Rápido answer at the addresses of application.yaml. The check prints
 * the hash and the canonical JSON of each tool they publish, what a person reads before approving, and asks the
 * estimate of the claim SIN-2026-000777 through the layer of the Aurora, pinned by application.yaml.
 */
@SpringBootTest
@Import(TestPolicyServer.class)
class PartnerCatalogCheck {

    @Autowired
    List<SyncModernMcpConnection> connections;

    @Autowired
    RepairShop repairShop;

    @Test
    void theCatalogsOfThePartners() {
        for (String name : List.of("repair-shop", "tow")) {
            SyncModernMcpConnection connection = connections.stream()
                    .filter(candidate -> candidate.info().name().equals(name))
                    .findFirst()
                    .orElseThrow();
            connection
                    .client()
                    .listTools()
                    .skipCache()
                    .list()
                    .tools()
                    .forEach(tool -> System.out.printf(
                            "== %s %s%n  sha256 %s%n  %s%n",
                            name, tool.name(), PartnerToolCatalog.hash(tool), PartnerToolCatalog.canonical(tool)));
        }
        System.out.printf(
                "== the estimate of SIN-2026-000777: %s%n", repairShop.estimate("SIN-2026-000777", "BRA2E19"));
    }
}
