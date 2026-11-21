package id.ac.ui.cs.apap.simbg5.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import id.ac.ui.cs.apap.simbg5.observability.RequestIds;
import id.ac.ui.cs.apap.simbg5.security.ApiKeyAuthenticationFilter;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.web.client.ResourceAccessException;

class InternalApiClientFactoryTest {

    private final Map<String, String> received = new ConcurrentHashMap<>();
    private HttpServer server;

    @AfterEach
    void tearDown() {
        MDC.clear();
        if (server != null) {
            server.stop(0);
        }
    }

    private InternalApiClientFactory factory() throws Exception {
        server = ClientTestSupport.server(200, exchange -> exchange.getRequestHeaders()
                .forEach((name, values) -> received.put(name.toLowerCase(), values.getFirst())));
        return new InternalApiClientFactory(ClientTestSupport.properties(ClientTestSupport.url(server)),
                ClientTestSupport.SECURITY);
    }

    @Test
    void rejectsUnknownService() throws Exception {
        assertThatThrownBy(() -> factory().forService("missing")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void reusesOneClientPerService() throws Exception {
        InternalApiClientFactory factory = factory();

        assertThat(factory.forService("peer")).isSameAs(factory.forService("peer"));
    }

    @Test
    void sendsApiKeyAndForwardsRequestId() throws Exception {
        InternalApiClientFactory factory = factory();
        MDC.put(RequestIds.MDC_KEY, "req-123");

        String body = factory.forService("peer").get().uri("/api/internal/ping").retrieve().body(String.class);

        assertThat(body).isEqualTo("pong");
        assertThat(received).containsEntry(ApiKeyAuthenticationFilter.HEADER.toLowerCase(), "shared-key")
                .containsEntry(RequestIds.HEADER.toLowerCase(), "req-123");
    }

    @Test
    void omitsRequestIdOutsideARequest() throws Exception {
        factory().forService("peer").get().uri("/x").retrieve().toBodilessEntity();

        assertThat(received).doesNotContainKey(RequestIds.HEADER.toLowerCase());
    }

    @Test
    void surfacesUnreachableServiceAsResourceAccessException() {
        var factory = new InternalApiClientFactory(ClientTestSupport.properties("http://localhost:1"),
                ClientTestSupport.SECURITY);

        assertThatThrownBy(() -> factory.forService("peer").get().uri("/x").retrieve().body(String.class))
                .isInstanceOf(ResourceAccessException.class);
    }
}
