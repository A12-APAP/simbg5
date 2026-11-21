package id.ac.ui.cs.apap.simbg5.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import id.ac.ui.cs.apap.simbg5.security.ApiKeyAuthenticationFilter;
import id.ac.ui.cs.apap.simbg5.security.SecurityProperties;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.ResourceAccessException;

class InternalApiClientFactoryTest {

    private static final SecurityProperties SECURITY = new SecurityProperties(
            "x".repeat(32), "shared-key", "401", "403", "Unauthorized", List.of());

    private static InternalApiClientFactory factoryFor(String baseUrl) {
        var clientProperties = new ClientProperties(
                Duration.ofMillis(500), Duration.ofMillis(500), Map.of("peer", URI.create(baseUrl)));
        return new InternalApiClientFactory(clientProperties, SECURITY);
    }

    @Test
    void rejectsUnknownService() {
        assertThatThrownBy(() -> factoryFor("http://localhost:1").forService("missing"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void sendsApiKeyToConfiguredBaseUrl() throws Exception {
        AtomicReference<String> receivedKey = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/api/internal/ping", exchange -> {
            receivedKey.set(exchange.getRequestHeaders().getFirst(ApiKeyAuthenticationFilter.HEADER));
            byte[] body = "pong".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        try {
            String baseUrl = "http://localhost:" + server.getAddress().getPort();
            String body = factoryFor(baseUrl).forService("peer")
                    .get().uri("/api/internal/ping").retrieve().body(String.class);

            assertThat(body).isEqualTo("pong");
            assertThat(receivedKey.get()).isEqualTo("shared-key");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void surfacesUnreachableServiceAsResourceAccessException() {
        var client = factoryFor("http://localhost:1").forService("peer");

        assertThatThrownBy(() -> client.get().uri("/x").retrieve().body(String.class))
                .isInstanceOf(ResourceAccessException.class);
    }
}
