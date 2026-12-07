package br.com.aurora.labs.restclient;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

/** A tow partner on a free port of this machine: it knows one plate, and answers any other with a 404 problem. */
final class FakeTowPartner {

    private FakeTowPartner() {}

    static HttpServer start() throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/eta/", exchange -> {
            String plate = exchange.getRequestURI().getPath().substring("/eta/".length());
            if (plate.equals("ABC1D23")) {
                send(exchange, 200, "application/json", "{\"minutes\": 35}");
            } else {
                send(
                        exchange,
                        404,
                        "application/problem+json",
                        "{\"title\": \"Unknown plate\", \"detail\": \"No car with plate " + plate + "\"}");
            }
        });
        server.start();
        return server;
    }

    private static void send(HttpExchange exchange, int status, String type, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", type);
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }
}
