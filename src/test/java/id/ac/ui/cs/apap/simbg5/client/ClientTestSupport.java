package id.ac.ui.cs.apap.simbg5.client;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import id.ac.ui.cs.apap.simbg5.security.SecurityProperties;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** Builds client components against a tiny local HTTP server, without Spring. */
final class ClientTestSupport {

    static final SecurityProperties SECURITY = new SecurityProperties(
            "x".repeat(32), "shared-key", "401", "403", "Unauthorized", List.of());

    private ClientTestSupport() {
    }

    static ClientProperties properties(String baseUrl) {
        return new ClientProperties(Duration.ofMillis(500), Duration.ofMillis(500),
                Map.of("peer", URI.create(baseUrl)),
                new ClientProperties.CircuitBreaker(50, 4, 2, Duration.ofMinutes(1)));
    }

    static HttpServer server(int status, Consumer<HttpExchange> inspector) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/", exchange -> {
            inspector.accept(exchange);
            byte[] body = "pong".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        return server;
    }

    static String url(HttpServer server) {
        return "http://localhost:" + server.getAddress().getPort();
    }
}
