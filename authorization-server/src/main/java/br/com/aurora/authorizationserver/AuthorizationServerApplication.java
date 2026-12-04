package br.com.aurora.authorizationserver;

import java.util.List;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;

/** The authorization server of the Aurora: it says who calls a server, and what for (lesson 13-05). */
@SpringBootApplication
public class AuthorizationServerApplication {

    static final List<String> SECRETS = List.of(
            "AURORA_ASSISTANCE_CLIENT_SECRET",
            "AURORA_SHOP_CLIENT_SECRET",
            "AURORA_ADJUSTER_CLIENT_SECRET",
            "AURORA_AUTH_PASSWORD");

    public static void main(String[] args) {
        SpringApplication.run(AuthorizationServerApplication.class, args);
    }

    // As the request-state key of lesson 11-07: with no variable, Spring Boot binds the placeholder as its own text,
    // and the secret of a client would be written in application.yaml for anyone to read. The environment resolves
    // the placeholders strictly, and a missing or empty secret stops the server.
    @Bean
    InitializingBean secretsAreSet(Environment environment) {
        return () -> {
            for (String secret : SECRETS) {
                if (environment.getRequiredProperty(secret).isBlank()) {
                    throw new IllegalStateException(secret + " is empty");
                }
            }
        };
    }
}
