package br.com.aurora;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * The back office of Aurora: one application with the contexts as modules. It lives in {@code br.com.aurora}, so each
 * package right below it (shared, policy, inspection, claims) is an application module for Spring Modulith.
 */
@SpringBootApplication
public class BackofficeApplication {

    public static void main(String[] args) {
        SpringApplication.run(BackofficeApplication.class, args);
    }
}
