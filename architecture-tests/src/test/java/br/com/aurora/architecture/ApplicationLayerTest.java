package br.com.aurora.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

@AnalyzeClasses(packages = "br.com.aurora", importOptions = ImportOption.DoNotIncludeTests.class)
class ApplicationLayerTest {

    @ArchTest
    static final ArchRule applicationIsPlainJava = classes()
            .that()
            .resideInAPackage("br.com.aurora..application..")
            // The package-info only carries what Spring Modulith reads at build time (@NamedInterface, lesson 05-09);
            // nothing in it runs. Every class of the application is still checked.
            .and()
            .doNotHaveSimpleName("package-info")
            .should()
            .onlyDependOnClassesThat()
            .resideInAnyPackage("java..", "org.jspecify..", "br.com.aurora..domain..", "br.com.aurora..application..")
            .because("the use cases and their ports know the domain and nothing of the adapters around them");

    @ArchTest
    static final ArchRule applicationsDoNotCallEachOther = slices().matching("br.com.aurora.(*).application..")
            .should()
            .notDependOnEachOther()
            .because("a context asks another through a port of its own, implemented by an adapter");
}
