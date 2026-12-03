package br.com.oficinacentro;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * The MCP server of Oficina Centro. Another company: the Aurora does not write this catalog, and its code depends on
 * nothing of the Aurora (D22, lesson 11-11).
 */
@SpringBootApplication
public class RepairShopServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(RepairShopServerApplication.class, args);
    }
}
