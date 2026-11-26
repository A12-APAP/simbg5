package id.ac.ui.cs.apap.simbg5.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import id.ac.ui.cs.apap.simbg5.dto.SchoolResponseDTO;
import id.ac.ui.cs.apap.simbg5.exception.ServiceUnavailableException;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class RemoteMbg2ClientTest {

    private static final String SCHOOL = """
            {"id":"SKL0001","npsn":"25252525","namaSekolah":"SD Satu","jenjang":"SD",
            "provinsi":"Jawa Barat","kota":"Depok","kecamatan":"Beji","desa":"Pondok Cina","jalan":"Jalan A"}
            """;
    private static final String PATH = "/api/internal/sekolah";
    private HttpServer server;

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void decodesActualListAndDetailContractWithApiKey() throws IOException {
        var key = new AtomicReference<String>();
        var path = new AtomicReference<String>();
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext(PATH, exchange -> {
            key.set(exchange.getRequestHeaders().getFirst("X-API-KEY"));
            path.set(exchange.getRequestURI().getPath());
            String data = PATH.equals(path.get()) ? "[" + SCHOOL + "]" : SCHOOL;
            byte[] body = ("{\"status\":200,\"message\":\"Success\",\"data\":" + data + "}")
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();

        var client = client();
        var expected = new SchoolResponseDTO("SKL0001", "SD Satu", "SD",
                "Jalan A, Pondok Cina, Beji, Depok, Jawa Barat");
        assertThat(client.listSekolah()).containsExactly(expected);
        assertThat(path.get()).isEqualTo(PATH);
        assertThat(client.findSekolah("SKL0001")).contains(expected);
        assertThat(path.get()).isEqualTo(PATH + "/SKL0001");
        assertThat(key.get()).isEqualTo(ClientTestSupport.SECURITY.apiKey());
    }

    @Test
    void mapsProvider404ToMissingSchool() throws IOException {
        server = ClientTestSupport.server(404, exchange -> { });
        assertThat(client().findSekolah("SKL9999")).isEmpty();
    }

    @Test
    void readsTheIncidentListAndFlattenedDetailContract() throws IOException {
        String incidentPath = "/api/internal/insiden";
        String incident = """
                {"id":"INS001","sekolahId":"SKL0001","tanggalKejadian":"2026-11-26","jenis":"ALERGI",
                "deskripsi":"Laporan","status":"DIAJUKAN","riwayat":[]}
                """;
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext(incidentPath, exchange -> {
            boolean list = incidentPath.equals(exchange.getRequestURI().getPath());
            String body = "{\"status\":200,\"data\":" + (list ? "[" + incident + "]" : incident) + "}";
            byte[] payload = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, payload.length);
            exchange.getResponseBody().write(payload);
            exchange.close();
        });
        server.start();
        var client = client();
        var report = client.listIncidents().getFirst();
        assertThat(report.id()).isEqualTo("INS001");
        assertThat(report.sekolahId()).isEqualTo("SKL0001");
        assertThat(client.findIncident("INS001")).contains(report);
    }

    @Test
    void mapsMissingAndUnavailableIncidents() throws IOException {
        server = ClientTestSupport.server(404, exchange -> { });
        assertThat(client().findIncident("missing")).isEmpty();
        assertThatThrownBy(() -> client().listIncidents()).isInstanceOf(ServiceUnavailableException.class);
    }

    @Test
    void mapsProviderFailureToServiceUnavailable() throws IOException {
        server = ClientTestSupport.server(503, exchange -> { });
        assertThatThrownBy(() -> client().listSekolah()).isInstanceOf(ServiceUnavailableException.class);
    }

    @Test
    void mapsReadTimeoutToServiceUnavailable() throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        var release = new CountDownLatch(1);
        server.createContext(PATH, exchange -> {
            try {
                release.await();
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            } finally {
                exchange.close();
            }
        });
        server.start();
        try {
            assertThatThrownBy(() -> client().findSekolah("SKL0001"))
                    .isInstanceOf(ServiceUnavailableException.class);
        } finally {
            release.countDown();
        }
    }

    private RemoteMbg2Client client() {
        String url = ClientTestSupport.url(server);
        var defaults = ClientTestSupport.properties(url);
        var settings = new ClientProperties(defaults.connectTimeout(), defaults.readTimeout(),
                Map.of("mbg2", URI.create(url)), defaults.circuitBreaker());
        var factory = new InternalApiClientFactory(settings, ClientTestSupport.SECURITY);
        return new RemoteMbg2Client(new RemoteServiceCaller(factory, settings));
    }
}
