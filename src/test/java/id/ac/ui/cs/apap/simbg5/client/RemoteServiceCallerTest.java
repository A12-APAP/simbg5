package id.ac.ui.cs.apap.simbg5.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import id.ac.ui.cs.apap.simbg5.exception.ServiceUnavailableException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.HttpClientErrorException;

class RemoteServiceCallerTest {

    private static final String MESSAGE = "Layanan contoh tidak tersedia";

    private final AtomicInteger hits = new AtomicInteger();
    private HttpServer server;

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    private RemoteServiceCaller callerAnswering(int status) throws Exception {
        server = ClientTestSupport.server(status, exchange -> hits.incrementAndGet());
        return caller(ClientTestSupport.url(server));
    }

    private static RemoteServiceCaller caller(String baseUrl) {
        ClientProperties properties = ClientTestSupport.properties(baseUrl);
        return new RemoteServiceCaller(new InternalApiClientFactory(properties, ClientTestSupport.SECURITY),
                properties);
    }

    private static String get(RemoteServiceCaller caller) {
        return caller.call("peer", MESSAGE, client -> client.get().uri("/x").retrieve().body(String.class));
    }

    @Test
    void returnsTheResponseBody() throws Exception {
        assertThat(get(callerAnswering(200))).isEqualTo("pong");
    }

    @Test
    void mapsUnreachableServiceTo503() {
        assertThatThrownBy(() -> get(caller("http://localhost:1")))
                .isInstanceOf(ServiceUnavailableException.class)
                .hasMessage(MESSAGE);
    }

    @Test
    void mapsServerErrorTo503() throws Exception {
        RemoteServiceCaller caller = callerAnswering(502);

        assertThatThrownBy(() -> get(caller)).isInstanceOf(ServiceUnavailableException.class);
    }

    @Test
    void leavesClientErrorsToTheCallerWithoutOpeningTheCircuit() throws Exception {
        RemoteServiceCaller caller = callerAnswering(404);

        for (int i = 0; i < 4; i++) {
            assertThatThrownBy(() -> get(caller)).isInstanceOf(HttpClientErrorException.NotFound.class);
        }
        assertThat(caller.state("peer")).isEqualTo(CircuitBreaker.State.CLOSED);
    }

    @Test
    void failsFastOnceTheCircuitIsOpen() throws Exception {
        RemoteServiceCaller caller = callerAnswering(500);
        for (int i = 0; i < 2; i++) {
            assertThatThrownBy(() -> get(caller)).isInstanceOf(ServiceUnavailableException.class);
        }
        int hitsBeforeOpen = hits.get();

        assertThat(caller.state("peer")).isEqualTo(CircuitBreaker.State.OPEN);
        assertThatThrownBy(() -> get(caller)).isInstanceOf(ServiceUnavailableException.class);
        assertThat(hits.get()).isEqualTo(hitsBeforeOpen);
    }
}
