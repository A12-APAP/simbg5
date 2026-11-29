package id.ac.ui.cs.apap.simbg5.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import id.ac.ui.cs.apap.simbg5.exception.NotFoundException;
import id.ac.ui.cs.apap.simbg5.exception.ServiceUnavailableException;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class RemoteMbg4ClientTest {

    private static final String PATH = "/api/internal/pesanan";
    private static final String JSON = """
            {"id":"test-order","dapurId":"DPR1","pemasok":"Test","tanggalPesanan":"2026-11-26",
            "status":"DITUTUP","detail":[{"id":"line","bahanBakuId":"material","namaBahan":"Test material",
            "jumlahDiterima":2.5,"hargaSatuan":100,"nilaiDiterima":250}],"totalNilaiDiterima":250}
            """;
    private HttpServer server;

    @AfterEach
    void stop() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void mapsListAndDetailFromProviderContract() throws IOException {
        var observed = new AtomicReference<String>();
        var key = new AtomicReference<String>();
        serve(observed, key, JSON);
        var client = client();
        var orders = client.listEligibleOrders("DPR1", LocalDate.parse("2026-11-26"), null);
        assertThat(observed.get()).isEqualTo(PATH + "?dapurId=DPR1&tanggalAwal=2026-11-26");
        assertThat(orders).hasSize(1);
        var order = client.requireEligibleOrder("test-order");
        assertThat(order).isEqualTo(orders.getFirst());
        assertThat(order.totalNilaiDiterima()).isEqualTo(250);
        assertThat(order.detail().getFirst().jumlahDiterima()).isEqualByComparingTo("2.5");
        assertThat(observed.get()).isEqualTo(PATH + "/test-order");
        assertThat(key.get()).isEqualTo(ClientTestSupport.SECURITY.apiKey());
    }

    @Test
    void mapsProviderNotFound() throws IOException {
        server = ClientTestSupport.server(404, exchange -> { });
        assertThatThrownBy(() -> client().requireEligibleOrder("missing")).isInstanceOf(NotFoundException.class);
    }

    @Test
    void mapsProviderUnavailable() throws IOException {
        server = ClientTestSupport.server(503, exchange -> { });
        assertThatThrownBy(() -> client().requireEligibleOrder("any")).isInstanceOf(ServiceUnavailableException.class);
    }

    @Test
    void mapsRejectedProviderCredentialsOnBothOperations() throws IOException {
        server = ClientTestSupport.server(403, exchange -> { });
        var client = client();
        assertThatThrownBy(() -> client.listEligibleOrders(null, null, null))
                .isInstanceOf(ServiceUnavailableException.class);
        assertThatThrownBy(() -> client.requireEligibleOrder("PO1")).isInstanceOf(ServiceUnavailableException.class);
    }

    @Test
    void rejectsAnOrderWithAnIneligibleStatusEvenIfProviderReturns200() throws IOException {
        serve(new AtomicReference<>(), new AtomicReference<>(), JSON.replace("DITUTUP", "DIPESAN"));
        assertThatThrownBy(() -> client().requireEligibleOrder("test-order"))
                .isInstanceOf(ServiceUnavailableException.class);
    }

    @Test
    void rejectsIncompleteSuccessResponsesInsteadOfReturningAnEmptyCatalog() throws IOException {
        serve(new AtomicReference<>(), new AtomicReference<>(), "null");
        assertThatThrownBy(() -> client().requireEligibleOrder("test-order"))
                .isInstanceOf(ServiceUnavailableException.class);
    }

    private void serve(AtomicReference<String> observed, AtomicReference<String> key, String orderJson)
            throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext(PATH, exchange -> {
            observed.set(exchange.getRequestURI().toString());
            key.set(exchange.getRequestHeaders().getFirst("X-API-KEY"));
            String data = PATH.equals(exchange.getRequestURI().getPath()) ? "[" + orderJson + "]" : orderJson;
            byte[] body = ("{\"status\":200,\"data\":" + data + "}").getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
    }

    private Mbg4Client client() {
        String url = ClientTestSupport.url(server);
        var defaults = ClientTestSupport.properties(url);
        var settings = new ClientProperties(defaults.connectTimeout(), defaults.readTimeout(),
                Map.of("mbg4", URI.create(url)), defaults.circuitBreaker());
        var factory = new InternalApiClientFactory(settings, ClientTestSupport.SECURITY);
        return new RemoteMbg4Client(new RemoteServiceCaller(factory, settings));
    }
}
