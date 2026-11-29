package id.ac.ui.cs.apap.simbg5.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import id.ac.ui.cs.apap.simbg5.exception.ServiceUnavailableException;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class RemoteMbg3ClientTest {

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
    void fetchesMappingsForOnlyTheRequestedKitchen() throws IOException {
        Mbg3Client mbg3 = client(200, """
                {"status":200,"data":[{"sekolahId":"SKL1","dapurId":"DPR1","statusSekolah":"AKTIF"}]}
                """);
        assertThat(mbg3.listSchoolIds("DPR1")).containsExactly("SKL1");
        assertThat(path.get()).isEqualTo("/api/internal/pemetaan-sekolah?dapurId=DPR1");
        assertThat(apiKey.get()).isEqualTo(ClientTestSupport.SECURITY.apiKey());
        assertThatThrownBy(() -> mbg3.listSchoolIds("DPR2")).isInstanceOf(ServiceUnavailableException.class);
    }

    @Test
    void returnsEmptyForAValidEmptyMapping() throws IOException {
        assertThat(client(200, "{\"status\":200,\"data\":[]}").listSchoolIds("DPR1")).isEmpty();
    }

    @Test
    void reportsMissingOrUnavailableProviderData() throws IOException {
        Mbg3Client mbg3 = client(503, "{\"status\":503}");
        assertThatThrownBy(() -> mbg3.listSchoolIds("DPR1")).isInstanceOf(ServiceUnavailableException.class);
    }

    @Test
    void treatsProviderAuthorizationFailureAsUnavailable() throws IOException {
        Mbg3Client mbg3 = client(403, "{\"status\":403}");
        assertThatThrownBy(() -> mbg3.listSchoolIds("DPR1")).isInstanceOf(ServiceUnavailableException.class);
    }

    @Test
    void rejectsAResponseWithoutMappingData() throws IOException {
        Mbg3Client mbg3 = client(200, "{\"status\":200,\"data\":null}");
        assertThatThrownBy(() -> mbg3.listSchoolIds("DPR1")).isInstanceOf(ServiceUnavailableException.class);
    }

    private Mbg3Client client(int status, String json) throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/", exchange -> {
            path.set(exchange.getRequestURI().toString());
            apiKey.set(exchange.getRequestHeaders().getFirst("X-API-KEY"));
            byte[] body = json.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        String url = ClientTestSupport.url(server);
        var defaults = ClientTestSupport.properties(url);
        var settings = new ClientProperties(defaults.connectTimeout(), defaults.readTimeout(),
                Map.of("mbg3", URI.create(url)), defaults.circuitBreaker());
        var factory = new InternalApiClientFactory(settings, ClientTestSupport.SECURITY);
        return new RemoteMbg3Client(new RemoteServiceCaller(factory, settings));
    }
}
