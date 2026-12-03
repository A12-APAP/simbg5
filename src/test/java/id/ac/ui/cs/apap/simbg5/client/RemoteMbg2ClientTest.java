package id.ac.ui.cs.apap.simbg5.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import id.ac.ui.cs.apap.simbg5.dto.response.school.SchoolResponseDTO;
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
import org.springframework.web.client.HttpClientErrorException;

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
    void distinguishesRejectedSchoolProviderCredentialsFromMissingSchool() throws IOException {
        server = ClientTestSupport.server(403, exchange -> { });
        assertThatThrownBy(() -> client().findSekolah("SKL0001"))
                .isInstanceOf(ServiceUnavailableException.class)
                .hasCauseInstanceOf(HttpClientErrorException.Forbidden.class);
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

    @Test
    void readsTheProposedPenaltyContractOnlyWithExplicitPaths() throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/api/internal/test-penalties", exchange -> {
            String path = exchange.getRequestURI().getPath();
            String row = """
                    {"id":"P1","incidentId":"I1","sekolahId":"SKL1","jenisDenda":"fixture","nominal":12500,
                     "alasan":"Uji","status":"fixture","ditetapkanAt":"2026-11-26T09:00:00+07:00","ditetapkanBy":"A1"}
                    """;
            String data = path.endsWith("/P1") ? row : "[" + row + "]";
            byte[] payload = ("{\"status\":200,\"data\":" + data + "}").getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, payload.length);
            try (exchange) {
                exchange.getResponseBody().write(payload);
            }
        });
        server.start();

        var penalty = penaltyClient().listPenalties().getFirst();
        assertThat(penalty.id()).isEqualTo("P1");
        assertThat(penalty.sekolahId()).isEqualTo("SKL1");
        assertThat(penalty.nominal()).isEqualByComparingTo("12500");
        assertThat(penaltyClient().findPenalty("P1")).contains(penalty);
        assertThatThrownBy(() -> client().listPenalties()).isInstanceOf(ServiceUnavailableException.class);
        assertThatThrownBy(() -> client().findPenalty("P1")).isInstanceOf(ServiceUnavailableException.class);
    }

    @Test
    void distinguishesMissingPenaltyFromUnavailableList() throws IOException {
        server = ClientTestSupport.server(404, exchange -> { });
        assertThat(penaltyClient().findPenalty("missing")).isEmpty();
        assertThatThrownBy(() -> penaltyClient().listPenalties()).isInstanceOf(ServiceUnavailableException.class);
    }

    @Test
    void mapsPenaltyProviderFailureToServiceUnavailable() throws IOException {
        server = ClientTestSupport.server(503, exchange -> { });
        assertThatThrownBy(() -> penaltyClient().findPenalty("P1")).isInstanceOf(ServiceUnavailableException.class);
    }

    @Test
    void distinguishesRejectedPenaltyProviderCredentialsFromMissingPenalty() throws IOException {
        server = ClientTestSupport.server(403, exchange -> { });
        assertThatThrownBy(() -> penaltyClient().findPenalty("P1")).isInstanceOf(ServiceUnavailableException.class);
    }

    private RemoteMbg2Client penaltyClient() {
        return client("/api/internal/test-penalties", "/api/internal/test-penalties/{id}");
    }

    @Test
    void forwardsOperatorScopeAndDecodesTheScopedSchools() throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        var query = new AtomicReference<String>();
        server.createContext(PATH, exchange -> {
            query.set(exchange.getRequestURI().getRawQuery());
            byte[] payload = """
                    {"status":200,"data":[{"id":"SKL1","namaSekolah":"SD Satu","jenjang":"SD",
                     "jalan":"Jalan Uji","kota":"Depok"}]}
                    """.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, payload.length);
            try (exchange) {
                exchange.getResponseBody().write(payload);
            }
        });
        server.start();

        var schools = client().listSchoolsForOperator("USR1");
        assertThat(query.get()).isEqualTo("operatorSekolahId=USR1");
        assertThat(schools).singleElement().satisfies(school -> {
            assertThat(school.id()).isEqualTo("SKL1");
            assertThat(school.address()).isEqualTo("Jalan Uji, Depok");
        });
    }

    @Test
    void neverFallsBackToPublicListsWhenOperatorQueryIsRejected() throws IOException {
        server = ClientTestSupport.server(403, exchange -> { });
        assertThatThrownBy(() -> client().listSchoolsForOperator("USR1"))
                .isInstanceOf(ServiceUnavailableException.class);
        assertThatThrownBy(() -> client().listSekolah()).isInstanceOf(ServiceUnavailableException.class);
        assertThatThrownBy(() -> client().findSekolah("SKL1")).isInstanceOf(ServiceUnavailableException.class);
        assertThatThrownBy(() -> client().findIncident("IN1")).isInstanceOf(ServiceUnavailableException.class);
    }

    @Test
    void rejectsAnInvalidSuccessfulSchoolEnvelope() throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext(PATH, exchange -> {
            byte[] body = """
                    {"status":200,"data":null}
                    """.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (exchange) {
                exchange.getResponseBody().write(body);
            }
        });
        server.start();
        assertThatThrownBy(() -> client().listSekolah()).isInstanceOf(ServiceUnavailableException.class);
    }

    private RemoteMbg2Client client() {
        return client("", "");
    }

    private RemoteMbg2Client client(String listPath, String detailPath) {
        String url = ClientTestSupport.url(server);
        var defaults = ClientTestSupport.properties(url);
        var settings = new ClientProperties(defaults.connectTimeout(), defaults.readTimeout(),
                Map.of("mbg2", URI.create(url)), defaults.circuitBreaker());
        var factory = new InternalApiClientFactory(settings, ClientTestSupport.SECURITY);
        return new RemoteMbg2Client(new RemoteServiceCaller(factory, settings), listPath, detailPath);
    }
}
