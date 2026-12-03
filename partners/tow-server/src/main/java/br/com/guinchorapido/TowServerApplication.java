package br.com.guinchorapido;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * The MCP server of Guincho Rápido. Another company: the Aurora does not write this catalog, and its code depends on
 * nothing of the Aurora (D22, lesson 11-11).
 */
@SpringBootApplication
public class TowServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(TowServerApplication.class, args);
    }
}
