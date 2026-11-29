package br.com.aurora;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

/** Spring Modulith reads the compiled classes and checks the modules: no cycles, and no access to another's internals. */
class ModularityTest {

    private final ApplicationModules modules = ApplicationModules.of(BackofficeApplication.class);

    @Test
    void printsTheModules() {
        modules.forEach(System.out::println);
    }

    @Test
    void verifiesTheModules() {
        modules.verify();
    }
}
