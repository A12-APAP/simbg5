package id.ac.ui.cs.apap.simbg5.controller;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import id.ac.ui.cs.apap.simbg5.client.Mbg2Client;
import id.ac.ui.cs.apap.simbg5.client.Mbg3Client;
import id.ac.ui.cs.apap.simbg5.client.Mbg4Client;
import id.ac.ui.cs.apap.simbg5.client.Mbg4Client.PurchaseOrder;
import id.ac.ui.cs.apap.simbg5.config.CorsProperties;
import id.ac.ui.cs.apap.simbg5.config.JwtConfig;
import id.ac.ui.cs.apap.simbg5.config.SecurityConfig;
import id.ac.ui.cs.apap.simbg5.config.TimeConfig;
import id.ac.ui.cs.apap.simbg5.config.WebConfig;
import id.ac.ui.cs.apap.simbg5.dto.response.incident.IncidentResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.school.SchoolResponseDTO;
import id.ac.ui.cs.apap.simbg5.exception.ServiceUnavailableException;
import id.ac.ui.cs.apap.simbg5.model.Budget;
import id.ac.ui.cs.apap.simbg5.model.BudgetStatus;
import id.ac.ui.cs.apap.simbg5.model.Claim;
import id.ac.ui.cs.apap.simbg5.model.DendaInsiden;
import id.ac.ui.cs.apap.simbg5.query.incident.DendaInsidenServiceImpl;
import id.ac.ui.cs.apap.simbg5.repository.ledger.InvoicePaymentRepository;
import id.ac.ui.cs.apap.simbg5.repository.BudgetComponentRepository;
import id.ac.ui.cs.apap.simbg5.repository.BudgetRepository;
import id.ac.ui.cs.apap.simbg5.repository.ClaimRepository;
import id.ac.ui.cs.apap.simbg5.repository.DendaInsidenRepository;
import id.ac.ui.cs.apap.simbg5.repository.ledger.ClaimStatusLogRepository;
import id.ac.ui.cs.apap.simbg5.repository.SequenceIdGenerator;
import id.ac.ui.cs.apap.simbg5.security.BaseResponseWriter;
import id.ac.ui.cs.apap.simbg5.security.SecurityProperties;
import id.ac.ui.cs.apap.simbg5.service.BudgetComponentServiceImpl;
import id.ac.ui.cs.apap.simbg5.service.BudgetServiceImpl;
import id.ac.ui.cs.apap.simbg5.repository.ClaimItemRepository;
import id.ac.ui.cs.apap.simbg5.service.ClaimServiceImpl;
import id.ac.ui.cs.apap.simbg5.security.scope.SchoolScope;
import id.ac.ui.cs.apap.simbg5.support.JwtTestTokens;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;

@WebMvcTest({ClaimSelectionController.class, ClaimProcurementController.class, InternalFinanceController.class,
        DendaInsidenController.class})
@Import({SecurityConfig.class, JwtConfig.class, WebConfig.class, BaseResponseWriter.class, TimeConfig.class,
        BudgetServiceImpl.class, BudgetComponentServiceImpl.class, ClaimServiceImpl.class,
        SchoolScope.class, DendaInsidenServiceImpl.class,
        id.ac.ui.cs.apap.simbg5.service.DendaInsidenServiceImpl.class})
@EnableConfigurationProperties({SecurityProperties.class, CorsProperties.class})
@ActiveProfiles("test")
class FinanceReadApiTest {

    private static final LocalDate DATE = LocalDate.of(2026, 11, 27);
    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-11-27T08:00:00+07:00");
    private static final String AUTH = HttpHeaders.AUTHORIZATION;
    private static final String HEAD = JwtTestTokens.bearer("KEPALA_SPPG");
    private static final String COORDINATOR = JwtTestTokens.bearer("KOORDINATOR_BGN");
    private static final String ADMIN = JwtTestTokens.bearer("ADMIN");
    private static final String SCHOOL = "SKL1";
    private static final String KITCHEN = JwtTestTokens.DAPUR_ID;
    private static final String BUDGET = "ANG1";
    private static final String CLAIM = "CLM1";

    @Autowired
    private MockMvc mvc;
    @MockitoBean
    private InvoicePaymentRepository payments;

    @MockitoBean
    private Mbg3Client mbg3;
    @MockitoBean
    private Mbg4Client mbg4;
    @MockitoBean
    private Mbg2Client mbg2;
    @MockitoBean
    private BudgetComponentRepository components;
    @MockitoBean
    private BudgetRepository budgetRepository;
    @MockitoBean
    private ClaimRepository claims;
    @MockitoBean
    private ClaimItemRepository claimItems;
    @MockitoBean
    private DendaInsidenRepository dendaInsidenRepository;
    @MockitoBean
    private ClaimStatusLogRepository history;
    @MockitoBean
    private SequenceIdGenerator ids;
    @MockitoBean
    private PlatformTransactionManager transactions;

    @Test
    void bindsReadOnlyIncidentListAndDetailToTheMbg2Contract() throws Exception {
        String path = "/api/denda/insiden";
        var incident = new IncidentResponseDTO("INS1", SCHOOL, "SD Satu", DATE,
                "ALERGI", "RINGAN", "Audit", "DILAPORKAN");
        when(mbg2.listIncidents()).thenReturn(List.of(incident));
        when(mbg2.findIncident(incident.id())).thenReturn(Optional.of(incident));
        mvc.perform(get(path).header(AUTH, ADMIN)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(incident.id()));
        mvc.perform(get(path + "/" + incident.id()).header(AUTH, COORDINATOR)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sekolahId").value(SCHOOL));
        mvc.perform(get(path + "/missing").header(AUTH, ADMIN)).andExpect(status().isNotFound());
        mvc.perform(get(path).header(AUTH, HEAD)).andExpect(status().isForbidden());
    }

    @Test
    void readsLocallyOwnedPenaltiesAndRestrictsOperatorsToTheirSchools() throws Exception {
        var ownIncident = new IncidentResponseDTO("INS1", SCHOOL, "SD Satu", DATE,
                "ALERGI", "RINGAN", "Laporan", "SELESAI");
        var otherIncident = new IncidentResponseDTO("INS2", "SKL2", "SD Dua", DATE,
                "KECELAKAAN", "RINGAN", "Laporan lain", "SELESAI");
        var ownPenalty = penalty("DND1", ownIncident);
        var otherPenalty = penalty("DND2", otherIncident);
        var newest = Sort.by(Sort.Direction.DESC, "ditetapkanAt", "id");
        when(dendaInsidenRepository.findAll(newest)).thenReturn(List.of(ownPenalty, otherPenalty));
        when(dendaInsidenRepository.findAllBySekolahIdIn(Set.of(SCHOOL), newest)).thenReturn(List.of(ownPenalty));
        when(dendaInsidenRepository.findById(ownPenalty.getId())).thenReturn(Optional.of(ownPenalty));
        when(dendaInsidenRepository.findById(otherPenalty.getId())).thenReturn(Optional.of(otherPenalty));
        when(mbg2.listSchoolsForOperator(JwtTestTokens.USER_ID))
                .thenReturn(List.of(new SchoolResponseDTO(SCHOOL, "SD Satu", "SD", "Jalan A")));
        when(mbg2.listIncidents()).thenReturn(List.of(ownIncident, otherIncident));
        when(mbg2.findIncident(ownIncident.id())).thenReturn(Optional.of(ownIncident));

        mvc.perform(get("/api/denda").header(AUTH, ADMIN)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].laporanInsiden.namaSekolah").value("SD Satu"));
        mvc.perform(get("/api/denda").header(AUTH, COORDINATOR)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2));
        mvc.perform(get("/api/denda").header(AUTH, JwtTestTokens.bearer("OPERATOR_SEKOLAH")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].sekolahId").value(SCHOOL));
        mvc.perform(get("/api/denda/DND1").header(AUTH, ADMIN)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.laporanInsidenId").value(ownIncident.id()))
                .andExpect(jsonPath("$.data.nominal").value(250000));
        mvc.perform(get("/api/denda/DND1").header(AUTH, JwtTestTokens.bearer("OPERATOR_SEKOLAH")))
                .andExpect(status().isOk());
        mvc.perform(get("/api/denda/DND2").header(AUTH, JwtTestTokens.bearer("OPERATOR_SEKOLAH")))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/denda").header(AUTH, HEAD)).andExpect(status().isForbidden());
        mvc.perform(get("/api/denda")).andExpect(status().isUnauthorized());
        verify(mbg2, never()).findIncident(otherIncident.id());
    }

    @Test
    void returnsNotFoundForMissingPenaltyAndUnavailableForMissingSchoolScope() throws Exception {
        mvc.perform(get("/api/denda/missing").header(AUTH, ADMIN)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));

        when(mbg2.listSchoolsForOperator(JwtTestTokens.USER_ID))
                .thenThrow(new ServiceUnavailableException("Layanan sekolah tidak tersedia"));
        mvc.perform(get("/api/denda").header(AUTH, JwtTestTokens.bearer("OPERATOR_SEKOLAH")))
                .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.status").value(503));
    }

    @Test
    void rejectsAHeadTokenWithoutAKitchenBeforeContactingProviders() throws Exception {
        var claims = JwtTestTokens.claims("KEPALA_SPPG");
        claims.remove("dapurId");
        mvc.perform(get("/api/claim/anggaran").header(AUTH, JwtTestTokens.bearer(claims)))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.status").value(403));
        verifyNoInteractions(mbg2, mbg3, budgetRepository);
    }

    @Test
    void exposesOnlyKitchenSelectorsToKepala() throws Exception {
        String root = "/api/claim/anggaran";
        String detail = root + "/" + BUDGET + "/komponen";
        when(mbg3.listSchoolIds(KITCHEN)).thenReturn(Set.of(SCHOOL));
        when(budgetRepository.findSchoolId(BUDGET)).thenReturn(Optional.of(SCHOOL));
        var newest = Sort.by(Sort.Direction.DESC, "createdAt", "id");
        when(budgetRepository.findAllBySchoolIdIn(Set.of(SCHOOL), newest)).thenReturn(List.of(budget()));
        when(budgetRepository.existsById(BUDGET)).thenReturn(true);
        when(mbg2.listSekolah()).thenReturn(List.of(new SchoolResponseDTO(SCHOOL, "Sekolah", null, null)));
        mvc.perform(get(root).header(AUTH, HEAD)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].sekolahId").value(SCHOOL));
        mvc.perform(get(root).header(AUTH, ADMIN)).andExpect(status().isOk());
        mvc.perform(get(detail).header(AUTH, HEAD)).andExpect(status().isOk());
        mvc.perform(get(detail).header(AUTH, ADMIN)).andExpect(status().isOk());
        mvc.perform(get(root).header(AUTH, COORDINATOR)).andExpect(status().isForbidden());
        mvc.perform(get(root + "/unknown/komponen").header(AUTH, HEAD)).andExpect(status().isNotFound());
    }

    @Test
    void forwardsProcurementReadsWithScopeAndOutageHandling() throws Exception {
        when(claims.findById(CLAIM)).thenReturn(Optional.of(claim()));
        when(budgetRepository.findSchoolId(BUDGET)).thenReturn(Optional.of(SCHOOL));
        when(mbg3.listSchoolIds(KITCHEN)).thenReturn(Set.of(SCHOOL));
        String path = "/api/claim/" + CLAIM + "/pengadaan";
        String detail = path + "/PO1";
        mvc.perform(get(path).header(AUTH, HEAD).param("tanggalAwal", "2026-11-28")
                .param("tanggalAkhir", "2026-11-27")).andExpect(status().isBadRequest());
        verifyNoInteractions(mbg4);
        var order = new PurchaseOrder("PO1", KITCHEN, "Supplier", DATE, "DITUTUP", List.of(), 250);
        when(mbg4.listEligibleOrders(KITCHEN, null, null)).thenReturn(List.of(order));
        when(mbg4.requireEligibleOrder("PO1")).thenReturn(order);
        mvc.perform(get(path).header(AUTH, HEAD)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].totalNilaiDiterima").value(250));
        mvc.perform(get(detail).header(AUTH, HEAD)).andExpect(status().isOk());
        when(mbg4.listEligibleOrders(null, null, null)).thenThrow(new ServiceUnavailableException("MBG4 down"));
        mvc.perform(get(path).header(AUTH, COORDINATOR)).andExpect(status().isServiceUnavailable());
    }

    @Test
    void internalDetailsRequireAnApiKeyAndUseLocalFinanceData() throws Exception {
        when(budgetRepository.findById(BUDGET)).thenReturn(Optional.of(budget()));
        when(budgetRepository.existsById(BUDGET)).thenReturn(true);
        when(claims.findById(CLAIM)).thenReturn(Optional.of(claim()));
        String path = "/api/internal/anggaran/" + BUDGET;
        mvc.perform(get(path).header(AUTH, ADMIN)).andExpect(status().isUnauthorized());
        mvc.perform(get(path).header("X-API-KEY", JwtTestTokens.API_KEY)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.anggaran.id").value(BUDGET));
        mvc.perform(get("/api/internal/claim/" + CLAIM).header("X-API-KEY", JwtTestTokens.API_KEY))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("DRAFT"));
        mvc.perform(get("/api/internal/claim/missing").header("X-API-KEY", JwtTestTokens.API_KEY))
                .andExpect(status().isNotFound());
        verifyNoInteractions(mbg2, mbg3, mbg4);
    }

    private static Budget budget() {
        return new Budget(BUDGET, SCHOOL, DATE, DATE, 100, BudgetStatus.AKTIF, null, NOW);
    }

    private static Claim claim() {
        return new Claim(CLAIM, BUDGET, DATE, null, JwtTestTokens.USER_ID, NOW);
    }

    private static DendaInsiden penalty(String id, IncidentResponseDTO incident) {
        return new DendaInsiden(id, incident.id(), incident.sekolahId(), "Jenis fixture", BigDecimal.valueOf(250000),
                "status-fixture", "Alasan fixture", NOW, JwtTestTokens.USER_ID);
    }
}
