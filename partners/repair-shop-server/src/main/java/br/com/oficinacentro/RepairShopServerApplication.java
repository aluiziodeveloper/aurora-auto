package br.com.oficinacentro;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * The MCP server and the A2A agent of Oficina Centro. Another company: the Aurora does not write this catalog nor
 * this agent, and its code depends on nothing of the Aurora (D22, lessons 11-11 and 15-12). From lesson 15-14, the
 * agent trusts the tokens of the issuer of the Aurora: an address in its configuration, not code.
 */
@SpringBootApplication
public class RepairShopServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(RepairShopServerApplication.class, args);
    }
}
