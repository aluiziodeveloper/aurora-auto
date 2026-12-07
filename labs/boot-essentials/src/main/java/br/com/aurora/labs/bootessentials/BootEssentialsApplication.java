package br.com.aurora.labs.bootessentials;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class BootEssentialsApplication {

    public static void main(String[] args) {
        SpringApplication.run(BootEssentialsApplication.class, args);
    }
}
