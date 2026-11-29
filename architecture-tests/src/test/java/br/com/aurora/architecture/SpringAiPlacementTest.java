package br.com.aurora.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

@AnalyzeClasses(packages = "br.com.aurora", importOptions = ImportOption.DoNotIncludeTests.class)
class SpringAiPlacementTest {

    @ArchTest
    static final ArchRule springAiOnlyInAdapters = noClasses()
            .that()
            .resideOutsideOfPackage("br.com.aurora..adapters..")
            .should()
            .dependOnClassesThat()
            .resideInAPackage("org.springframework.ai..")
            .because("the model is a port of the application; Spring AI is one adapter of it (lesson 06-04)");
}
