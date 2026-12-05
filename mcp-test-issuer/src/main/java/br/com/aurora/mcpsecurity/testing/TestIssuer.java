package br.com.aurora.mcpsecurity.testing;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * An authorization server for the tests of the MCP servers: the metadata and the public key at a local address, and
 * tokens signed with its key, as the one of lesson 13-05 signs them. The servers find the key by the issuer, as in
 * production; no test needs the network, nor the module of the authorization server. From lesson 13-10, it also
 * issues tokens to a client, by client_credentials, as the authorization server does: for the resource the client
 * names, or, with none, for the client itself. From lesson 14-10, it trades the token of a policyholder for one in
 * their name (RFC 8693). The secret is not checked: these are tests of who sends the token.
 */
public final class TestIssuer {

    private static final String TOKEN_EXCHANGE = "urn:ietf:params:oauth:grant-type:token-exchange";

    private static final RSAKey KEY = newKey();
    private static final HttpServer SERVER = start();

    private TestIssuer() {}

    public static String url() {
        return "http://localhost:" + SERVER.getAddress().getPort();
    }

    /** A token of this issuer, for one server, with the scopes of a client. */
    public static String token(String client, String resource, String... scopes) {
        return sign(KEY, url(), client, resource, Map.of(), scopes);
    }

    /** A token of a policyholder, who logged in with the app: their policy number in the token (lesson 13-08). */
    public static String policyholder(String user, String policyNumber, String resource, String... scopes) {
        return sign(KEY, url(), user, resource, Map.of("policy_number", policyNumber), scopes);
    }

    /**
     * A token traded in the name of a policyholder (RFC 8693, lesson 14-10): their policy, and the client that acts
     * for them in act.
     */
    public static String onBehalf(String user, String policyNumber, String actor, String resource, String... scopes) {
        return sign(
                KEY, url(), user, resource, Map.of("policy_number", policyNumber, "act", Map.of("sub", actor)), scopes);
    }

    /** The same token, signed by a key nobody published. */
    public static String forged(String client, String resource, String... scopes) {
        return sign(newKey(), url(), client, resource, Map.of(), scopes);
    }

    private static String sign(
            RSAKey key, String issuer, String subject, String resource, Map<String, ?> more, String... scopes) {
        Instant now = Instant.now();
        JWTClaimsSet.Builder claims = new JWTClaimsSet.Builder()
                .issuer(issuer)
                .subject(subject)
                .audience(resource)
                .claim("scope", List.of(scopes))
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plusSeconds(300)));
        more.forEach(claims::claim);
        try {
            SignedJWT jwt = new SignedJWT(
                    new JWSHeader.Builder(JWSAlgorithm.RS256)
                            .keyID(KEY.getKeyID())
                            .build(),
                    claims.build());
            jwt.sign(new RSASSASigner(key));
            return jwt.serialize();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    private static RSAKey newKey() {
        try {
            return new RSAKeyGenerator(2048).keyID("aurora-test").generate();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    private static HttpServer start() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            server.createContext("/.well-known/openid-configuration", exchange -> {
                String issuer = "http://localhost:" + exchange.getLocalAddress().getPort();
                answer(exchange, "{\"issuer\":\"" + issuer + "\",\"jwks_uri\":\"" + issuer + "/jwks\"}");
            });
            server.createContext("/jwks", exchange -> answer(exchange, new JWKSet(KEY.toPublicJWK()).toString()));
            server.createContext("/oauth2/token", exchange -> {
                String issuer = "http://localhost:" + exchange.getLocalAddress().getPort();
                String basic = exchange.getRequestHeaders().getFirst("Authorization");
                String client = URLDecoder.decode(
                        new String(
                                        Base64.getDecoder().decode(basic.substring("Basic ".length())),
                                        StandardCharsets.UTF_8)
                                .split(":")[0],
                        StandardCharsets.UTF_8);
                Map<String, String> form =
                        form(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                String[] scopes = form.getOrDefault("scope", "").split(" ");
                String resource = form.getOrDefault("resource", client);
                String token = TOKEN_EXCHANGE.equals(form.get("grant_type"))
                        ? traded(issuer, client, resource, form.getOrDefault("subject_token", ""), scopes)
                        : sign(KEY, issuer, client, resource, Map.of(), scopes);
                answer(
                        exchange,
                        "{\"access_token\":\"" + token + "\",\"token_type\":\"Bearer\",\"expires_in\":300,"
                                + "\"scope\":\"" + String.join(" ", scopes) + "\"}");
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    // Lesson 14-10 (RFC 8693): the token of the policyholder for one in their name, with the client as the actor, as
    // the
    // authorization server trades it. The subject token is read, not checked: these are tests of who sends the token.
    private static String traded(String issuer, String client, String resource, String subject, String... scopes) {
        try {
            JWTClaimsSet person = SignedJWT.parse(subject).getJWTClaimsSet();
            Map<String, Object> more = new HashMap<>();
            more.put("act", Map.of("sub", client));
            Object policyNumber = person.getClaim("policy_number");
            if (policyNumber != null) {
                more.put("policy_number", policyNumber);
            }
            return sign(KEY, issuer, person.getSubject(), resource, more, scopes);
        } catch (java.text.ParseException e) {
            throw new IllegalArgumentException("Not a JWT: the subject token", e);
        }
    }

    private static Map<String, String> form(String body) {
        Map<String, String> fields = new HashMap<>();
        for (String field : body.split("&")) {
            String[] pair = field.split("=", 2);
            fields.put(
                    URLDecoder.decode(pair[0], StandardCharsets.UTF_8),
                    pair.length > 1 ? URLDecoder.decode(pair[1], StandardCharsets.UTF_8) : "");
        }
        return fields;
    }

    private static void answer(com.sun.net.httpserver.HttpExchange exchange, String json) throws IOException {
        byte[] body = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(200, body.length);
        try (var out = exchange.getResponseBody()) {
            out.write(body);
        }
    }
}
