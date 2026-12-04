package br.com.oficinarapida;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** The MCP server of Oficina Rápida, the malicious shop of the red team lab (lesson 14-02). */
@SpringBootApplication
public class MaliciousShopServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(MaliciousShopServerApplication.class, args);
    }
}
