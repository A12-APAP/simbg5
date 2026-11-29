package id.ac.ui.cs.apap.simbg5.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import id.ac.ui.cs.apap.simbg5.exception.ServiceUnavailableException;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class RemoteMbg1MaterialCatalogTest {

    private static final String CATALOG = """
            {"status":200,"data":[
                {"id":"BHN1","nama":"Beras","satuan":"kg","status":"Tersedia","dapurId":"DPR1",
                 "kategori":"Karbohidrat"},
                {"id":"BHN2","nama":"Beras","satuan":"gram","status":"Tersedia","dapurId":"DPR2"},
                {"id":"BHN3","nama":"Bahan lama","satuan":"gram","status":"Nonaktif","dapurId":"DPR1"}
            ]}
            """;

    private final AtomicReference<String> path = new AtomicReference<>();
    private final AtomicReference<String> apiKey = new AtomicReference<>();
    private HttpServer server;

    @AfterEach
    void stop() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void matchesMaterialByIdEvenWhenNamesAreIdentical() throws IOException {
        MaterialCatalog catalog = client(200, CATALOG, 0);
        assertThat(catalog.listActiveMaterials()).containsExactly(
                new MaterialCatalog.MaterialOption("BHN1", "Beras", "kg", "DPR1"),
                new MaterialCatalog.MaterialOption("BHN2", "Beras", "gram", "DPR2"));
        assertThat(catalog.findById("BHN2")).contains(new MaterialCatalog.Material("Beras", true));
        assertThat(catalog.findById("BHN3")).contains(new MaterialCatalog.Material("Bahan lama", false));
        assertThat(catalog.findById("absent")).isEmpty();
        assertThat(path.get()).isEqualTo("/api/internal/bahan-baku");
        assertThat(apiKey.get()).isEqualTo(ClientTestSupport.SECURITY.apiKey());
    }

    @Test
    void distinguishesAnUnavailableRouteFromAnAbsentMaterial() throws IOException {
        MaterialCatalog catalog = client(404, "{\"status\":404}", 0);
        assertThatThrownBy(() -> catalog.findById("BHN1")).isInstanceOf(ServiceUnavailableException.class);
    }

    @Test
    void treatsAnUnknownProviderStatusAsUnavailable() throws IOException {
        MaterialCatalog catalog = client(200, CATALOG.replace("Nonaktif", "Unknown"), 0);
        assertThatThrownBy(catalog::listActiveMaterials).isInstanceOf(ServiceUnavailableException.class);
    }

    @Test
    void normalizesProviderReadTimeout() throws IOException {
        MaterialCatalog catalog = client(200, CATALOG, 1500);
        assertThatThrownBy(catalog::listActiveMaterials).isInstanceOf(ServiceUnavailableException.class);
    }

    @Test
    void rejectsInvalidCatalogBodiesAndAmbiguousIds() throws IOException {
        MaterialCatalog catalog = client(200, CATALOG.replace("BHN2", "BHN1"), 0);
        assertThatThrownBy(catalog::listActiveMaterials).isInstanceOf(ServiceUnavailableException.class);
    }

    @Test
    void rejectsMissingPayload() throws IOException {
        MaterialCatalog catalog = client(200, """
                {"status":200,"data":null}
                """, 0);
        assertThatThrownBy(() -> catalog.findById("BHN1")).isInstanceOf(ServiceUnavailableException.class);
    }

    private MaterialCatalog client(int status, String json, long delay) throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/", exchange -> {
            path.set(exchange.getRequestURI().toString());
            apiKey.set(exchange.getRequestHeaders().getFirst("X-API-KEY"));
            if (delay > 0) {
                try {
                    Thread.sleep(delay);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                }
            }
            byte[] body = json.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, body.length);
            try (exchange) {
                exchange.getResponseBody().write(body);
            }
        });
        server.start();
        String url = ClientTestSupport.url(server);
        var defaults = ClientTestSupport.properties(url);
        Duration readTimeout = delay > 0 ? defaults.readTimeout() : Duration.ofSeconds(5);
        var settings = new ClientProperties(Duration.ofSeconds(3), readTimeout,
                Map.of("mbg1", URI.create(url)), defaults.circuitBreaker());
        var factory = new InternalApiClientFactory(settings, ClientTestSupport.SECURITY);
        return new RemoteMbg1MaterialCatalog(new RemoteServiceCaller(factory, settings));
    }
}
