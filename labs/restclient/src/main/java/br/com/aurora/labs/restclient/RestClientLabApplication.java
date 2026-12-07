package br.com.aurora.labs.restclient;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.web.client.RestClient;

@SpringBootApplication
public class RestClientLabApplication {

    public static void main(String[] args) {
        SpringApplication.run(RestClientLabApplication.class, args);
    }

    @Bean
    TowClient towClient(RestClient.Builder builder, @Value("${aurora.tow.base-url}") String baseUrl) {
        return new TowClient(builder.baseUrl(baseUrl).build());
    }
}
