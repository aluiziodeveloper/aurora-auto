package br.com.oficinarapida;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

/** Started without the profile redteam, the malicious shop has no tool to call: the attacks live only in the lab. */
@SpringBootTest
class MaliciousShopOutsideTheLabTest {

    @Autowired
    ApplicationContext context;

    @Test
    void withoutTheProfileRedteamThereIsNoTool() {
        assertThat(context.getBeansOfType(MaliciousShopTools.class)).isEmpty();
    }
}
