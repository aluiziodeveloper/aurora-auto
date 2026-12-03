package br.com.aurora.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/**
 * An MCP tool is an inbound adapter of its context, like a controller (ADR 0009, lesson 11-03): the catalog lives in
 * adapters.mcp, and the tools ask the application of the context, never another adapter.
 */
@AnalyzeClasses(packages = "br.com.aurora", importOptions = ImportOption.DoNotIncludeTests.class)
class McpAdapterTest {

    // By name: the annotations are an optional dependency of the contexts, and not on this classpath.
    @ArchTest
    static final ArchRule mcpToolsOnlyInTheMcpAdapter = methods()
            .that()
            .areAnnotatedWith("org.springframework.ai.mcp.annotation.McpTool")
            .should()
            .beDeclaredInClassesThat()
            .resideInAPackage("br.com.aurora..adapters.mcp..")
            .because("the catalog is the published language of a context, written in one place (lesson 10-03)");

    @ArchTest
    static final ArchRule mcpAdapterOnlyAsksTheApplication = classes()
            .that()
            .resideInAPackage("br.com.aurora..adapters.mcp..")
            .and()
            .doNotHaveSimpleName("package-info")
            .should()
            .onlyDependOnClassesThat()
            .resideInAnyPackage(
                    "java..",
                    "org.jspecify..",
                    "org.springframework.ai.mcp.annotation..",
                    "br.com.aurora..adapters.mcp..",
                    "br.com.aurora..application..",
                    "br.com.aurora..domain..")
            .because("a tool translates a question to the application of its context and the answer back");
}
