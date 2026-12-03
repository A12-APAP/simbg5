package id.ac.ui.cs.apap.simbg5;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import id.ac.ui.cs.apap.simbg5.client.Mbg2Client;
import id.ac.ui.cs.apap.simbg5.dto.response.incident.IncidentResponseDTO;
import id.ac.ui.cs.apap.simbg5.model.DendaInsiden;
import id.ac.ui.cs.apap.simbg5.repository.DendaInsidenRepository;
import id.ac.ui.cs.apap.simbg5.support.JwtTestTokens;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.springframework.test.web.servlet.ResultActions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class DendaInsidenIT {

    @Autowired
    private DendaInsidenRepository repository;

    private static final String BODY = """
            {"laporanInsidenId":"TEST","jenisDenda":"Jenis","alasan":"Uji","nominal":"9999999999999999999",
             "sekolahId":"FAKE","ditetapkanBy":"FAKE"}
            """;

    private ResultActions create(String role, String body) throws Exception {
        return mvc.perform(post("/api/denda").header(HttpHeaders.AUTHORIZATION, JwtTestTokens.bearer(role))
                .contentType("application/json").content(body));
    }

    private IncidentResponseDTO report(String id, String state) {
        return new IncidentResponseDTO(id, "SKL1", "Uji", LocalDate.now(), "Jenis", "RINGAN", "Uji", state);
    }

    @Test
    @Transactional
    void rejectsInvalidRequestsWithoutSaving() throws Exception {
        mvc.perform(post("/api/denda").contentType("application/json").content(BODY))
                .andExpect(status().isUnauthorized());
        create("OPERATOR_SEKOLAH", BODY).andExpect(status().isForbidden());
        for (String value : List.of("0", "-1", "1.5", "abc", "10000000000000000000")) {
            create("ADMIN", BODY.replace("9999999999999999999", value)).andExpect(status().isBadRequest());
        }
        for (String value : List.of("Jenis", "Uji", "TEST")) {
            create("ADMIN", BODY.replace(value, " ")).andExpect(status().isBadRequest());
        }
        create("ADMIN", BODY).andExpect(status().isNotFound());
        when(mbg2.findIncident("TEST")).thenReturn(Optional.of(report("TEST", "DITINJAU")));
        create("ADMIN", BODY).andExpect(status().isConflict());
        when(mbg2.findIncident("TEST")).thenThrow(
                new id.ac.ui.cs.apap.simbg5.exception.ServiceUnavailableException("MBG2"));
        create("ADMIN", BODY).andExpect(status().isServiceUnavailable());
        assertThat(repository.findByLaporanInsidenId("TEST")).isEmpty();
    }

    @Test
    @Transactional
    void lifecycleRetainsIdentityAndCancelledRecord() throws Exception {
        when(mbg2.findIncident("TEST")).thenReturn(Optional.of(report("TEST", "SELESAI")));
        create("ADMIN", BODY).andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.sekolahId").value("SKL1"))
                .andExpect(jsonPath("$.data.ditetapkanBy").value(JwtTestTokens.USER_ID))
                .andExpect(jsonPath("$.data.ditetapkanAt").isNotEmpty());
        var penalty = repository.findByLaporanInsidenId("TEST").orElseThrow();
        assertThat(penalty.getNominal()).isEqualByComparingTo("9999999999999999999");
        assertThat(penalty.getId()).matches("DND[0-9]{4,}");
        String path = "/api/denda/" + penalty.getId();
        String operator = JwtTestTokens.bearer("OPERATOR_SEKOLAH");
        String manager = JwtTestTokens.bearer("KOORDINATOR_BGN");
        String change = BODY.replace("TEST", "OTHER").replace("9999999999999999999", "500");
        String reason = "{\"cancellationReason\":\"Koreksi\"}";
        mvc.perform(put(path).header("Authorization", operator).contentType("application/json").content(change))
                .andExpect(status().isForbidden());
        mvc.perform(post(path + "/cancel").header("Authorization", operator)
                .contentType("application/json").content(reason)).andExpect(status().isForbidden());
        mvc.perform(put(path).header("Authorization", manager).contentType("application/json").content(change))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.nominal").value(500))
                .andExpect(jsonPath("$.data.laporanInsidenId").value("TEST"));
        mvc.perform(post(path + "/cancel").header("Authorization", manager)
                .contentType("application/json").content("{}")).andExpect(status().isBadRequest());
        mvc.perform(post(path + "/cancel").header("Authorization", manager)
                .contentType("application/json").content(reason)).andExpect(status().isOk());
        mvc.perform(get(path).header("Authorization", manager)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DIBATALKAN"))
                .andExpect(jsonPath("$.data.cancelledBy").value(JwtTestTokens.USER_ID))
                .andExpect(jsonPath("$.data.cancelledAt").isNotEmpty())
                .andExpect(jsonPath("$.data.cancellationReason").value("Koreksi"));
        mvc.perform(post(path + "/cancel").header("Authorization", manager)
                .contentType("application/json").content(reason)).andExpect(status().isConflict());
        mvc.perform(put(path).header("Authorization", manager).contentType("application/json").content(change))
                .andExpect(status().isConflict());
        create("ADMIN", BODY).andExpect(status().isConflict());
    }

    @Test
    void concurrentCoordinatorRequestsProduceOneRecord() throws Exception {
        var barrier = new CyclicBarrier(2);
        when(mbg2.findIncident("RACE")).thenAnswer(invocation -> {
            barrier.await(10, TimeUnit.SECONDS);
            return Optional.of(report("RACE", "SELESAI"));
        });
        Callable<Integer> submit = () -> create("KOORDINATOR_BGN", BODY.replace("TEST", "RACE"))
                .andReturn().getResponse().getStatus();
        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(submit);
            var second = pool.submit(submit);
            assertThat(List.of(first.get(), second.get())).containsExactlyInAnyOrder(201, 409);
        }
        assertThat(repository.findByLaporanInsidenId("RACE")).isPresent();
    }

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private Mbg2Client mbg2;

    @Test
    @Transactional
    void migrationPersistsPenaltyAndDatabaseRejectsDuplicateIncidentReference() throws Exception {
        var createdAt = OffsetDateTime.parse("2026-12-03T08:00:00+07:00");
        var penalty = new DendaInsiden("DND9000001", "INS0001", "SKL0001", "Jenis fixture",
                BigDecimal.valueOf(250000), "status-fixture", "Alasan fixture", createdAt, "USR0001");
        repository.saveAndFlush(penalty);

        var stored = repository.findById(penalty.getId()).orElseThrow();
        assertThat(stored.getLaporanInsidenId()).isEqualTo("INS0001");
        assertThat(stored.getSekolahId()).isEqualTo("SKL0001");
        assertThat(stored.getNominal()).isEqualByComparingTo("250000");
        var incident = new IncidentResponseDTO("INS0001", "SKL0001", "Sekolah Uji", LocalDate.of(2026, 12, 1),
                "INSIDEN", "RINGAN", "Deskripsi", "SELESAI");
        when(mbg2.findIncident("INS0001")).thenReturn(Optional.of(incident));
        when(mbg2.listIncidents()).thenReturn(List.of(incident));
        mvc.perform(get("/api/denda/DND9000001").header(HttpHeaders.AUTHORIZATION, JwtTestTokens.bearer("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.laporanInsidenId").value("INS0001"))
                .andExpect(jsonPath("$.data.laporanInsiden.namaSekolah").value("Sekolah Uji"));
        var duplicateIncident = new DendaInsiden("DND9000002", "INS0001", "SKL0001", "Jenis fixture",
                BigDecimal.valueOf(250000), "status-fixture", "Alasan fixture", createdAt, "USR0001");
        assertThatThrownBy(() -> repository.saveAndFlush(duplicateIncident))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
