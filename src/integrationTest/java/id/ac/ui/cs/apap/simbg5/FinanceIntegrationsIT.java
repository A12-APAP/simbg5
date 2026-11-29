package id.ac.ui.cs.apap.simbg5;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import id.ac.ui.cs.apap.simbg5.client.MaterialCatalog;
import id.ac.ui.cs.apap.simbg5.client.Mbg2Client;
import id.ac.ui.cs.apap.simbg5.client.Mbg3Client;
import id.ac.ui.cs.apap.simbg5.client.Mbg4Client;
import id.ac.ui.cs.apap.simbg5.client.Mbg4Client.PurchaseOrder;
import id.ac.ui.cs.apap.simbg5.client.Mbg4Client.ReceivedLine;
import id.ac.ui.cs.apap.simbg5.dto.request.budgetcomponent.AddBudgetComponentRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.request.budget.AddBudgetRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.request.claimitem.AddClaimItemRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.request.claim.AddClaimRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.request.claim.ChangeClaimStatusRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.school.SchoolResponseDTO;
import id.ac.ui.cs.apap.simbg5.exception.ServiceUnavailableException;
import id.ac.ui.cs.apap.simbg5.model.BudgetStatus;
import id.ac.ui.cs.apap.simbg5.model.ClaimStatus;
import id.ac.ui.cs.apap.simbg5.model.RateBasis;
import id.ac.ui.cs.apap.simbg5.security.CurrentUser;
import id.ac.ui.cs.apap.simbg5.security.Role;
import id.ac.ui.cs.apap.simbg5.service.BudgetComponentService;
import id.ac.ui.cs.apap.simbg5.service.BudgetService;
import id.ac.ui.cs.apap.simbg5.service.ClaimItemService;
import id.ac.ui.cs.apap.simbg5.service.ClaimService;
import id.ac.ui.cs.apap.simbg5.support.JwtTestTokens;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Real SIMBG5 PostgreSQL and security filters, using peer service doubles. */
@SpringBootTest(properties = {
    "simbg.bukti-pengeluaran.max-bytes=128",
    "simbg.bukti-pengeluaran.allowed-types=application/pdf"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class FinanceIntegrationsIT {

    private static final LocalDate DATE = LocalDate.of(2026, 11, 26);
    private static final String SCHOOL = "SKL9001";
    private static final String MATERIAL = "ingredient-fixture";
    private static final String KITCHEN = JwtTestTokens.DAPUR_ID;
    private static final String AUTH = HttpHeaders.AUTHORIZATION;
    private static final String HEAD_TOKEN = JwtTestTokens.bearer("KEPALA_SPPG");
    private static final String ADMIN_TOKEN = JwtTestTokens.bearer("ADMIN");
    private static final String COORD_TOKEN = JwtTestTokens.bearer("KOORDINATOR_BGN");
    private static final CurrentUser HEAD =
            new CurrentUser(JwtTestTokens.USER_ID, "head", "Kepala", Role.KEPALA_SPPG, KITCHEN);
    private static final CurrentUser ADMIN = new CurrentUser("ADMIN-1", "admin", "Admin", Role.ADMIN, null);
    private static final String CLAIM_PATH = "/api/claim";
    private static final byte[] PDF = "%PDF-1.4\nDocument under test\n%%EOF".getBytes(StandardCharsets.US_ASCII);

    @Autowired
    private MockMvc mvc;
    @Autowired
    private BudgetService budgets;
    @Autowired
    private BudgetComponentService components;
    @Autowired
    private ClaimService claims;

    @Autowired
    private ClaimItemService claimItems;
    @Autowired
    private JdbcTemplate jdbc;
    @MockitoBean
    private Mbg2Client mbg2;
    @MockitoBean
    private Mbg3Client mbg3;
    @MockitoBean
    private Mbg4Client mbg4;
    @MockitoBean
    private MaterialCatalog catalog;

    private String budgetId;
    private String componentId;

    @BeforeEach
    void seed() {
        var school = new SchoolResponseDTO(SCHOOL, "SD Satu", "SD", "Jalan A");
        when(mbg2.findSekolah(SCHOOL)).thenReturn(Optional.of(school));
        when(mbg2.listSekolah()).thenReturn(List.of(school));
        when(mbg3.listSchoolIds(KITCHEN)).thenReturn(Set.of(SCHOOL));
        when(catalog.findById(MATERIAL)).thenReturn(Optional.of(new MaterialCatalog.Material("Beras", true)));
        budgetId = budgets.createBudget(new AddBudgetRequestDTO(
                SCHOOL, DATE, DATE, BigDecimal.valueOf(100), BudgetStatus.AKTIF, null)).id();
        componentId = components.addBudgetComponent(budgetId, new AddBudgetComponentRequestDTO(
                MATERIAL, BigDecimal.valueOf(100), BigDecimal.TEN, RateBasis.TOTAL, null)).id();
    }

    @Test
    void scopesClaimSelectorsAndDraftCreationToTheJwtKitchen() throws Exception {
        String budgetSelector = CLAIM_PATH + "/anggaran";
        String componentSelector = budgetSelector + "/" + budgetId + "/komponen";
        mvc.perform(get(budgetSelector)).andExpect(status().isUnauthorized());
        mvc.perform(get(budgetSelector).header(AUTH, COORD_TOKEN)).andExpect(status().isForbidden());
        mvc.perform(get(budgetSelector).header(AUTH, HEAD_TOKEN)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(budgetId))
                .andExpect(jsonPath("$.data[0].sekolahId").value(SCHOOL));
        mvc.perform(get(componentSelector).header(AUTH, HEAD_TOKEN)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(componentId));
        String budgetPath = "/api/anggaran/" + budgetId;
        mvc.perform(get(budgetPath).header(AUTH, HEAD_TOKEN)).andExpect(status().isForbidden());
        mvc.perform(get(budgetPath + "/komponen/" + componentId).header(AUTH, HEAD_TOKEN))
                .andExpect(status().isForbidden());
        String claimPath = CLAIM_PATH + "/" + draft(HEAD);
        mvc.perform(get(claimPath).header(AUTH, HEAD_TOKEN)).andExpect(status().isOk());

        when(mbg3.listSchoolIds(KITCHEN)).thenReturn(Set.of("SKL-outside"));
        mvc.perform(get(budgetSelector).header(AUTH, HEAD_TOKEN)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isEmpty());
        mvc.perform(get(componentSelector).header(AUTH, HEAD_TOKEN)).andExpect(status().isForbidden());
        mvc.perform(put(claimPath).header(AUTH, HEAD_TOKEN).contentType(MediaType.APPLICATION_JSON)
                .content("{\"claimDate\":\"" + DATE + "\",\"description\":\"out of scope\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(get(claimPath).header(AUTH, HEAD_TOKEN)).andExpect(status().isForbidden());
        createDraft(HEAD_TOKEN).andExpect(status().isForbidden());
    }

    @Test
    void procurementReadsEnforceClaimAndKitchenScope() throws Exception {
        String headClaim = draft(HEAD);
        String adminClaim = draft(ADMIN);
        String path = CLAIM_PATH + "/" + headClaim + "/pengadaan";
        var line = new ReceivedLine("POD1", MATERIAL, "Beras", new BigDecimal("2.5"), 100, 250);
        var allowed = new PurchaseOrder("PO1", KITCHEN, "Pemasok", DATE, "SELESAI", List.of(line), 250);
        var other = new PurchaseOrder("PO2", "outside", "Pemasok", DATE, "DITUTUP", List.of(line), 250);
        when(mbg4.listEligibleOrders(KITCHEN, null, null)).thenReturn(List.of(allowed, other));
        when(mbg4.requireEligibleOrder("PO1")).thenReturn(allowed);
        when(mbg4.requireEligibleOrder("PO2")).thenReturn(other);

        mvc.perform(get(path).header(AUTH, HEAD_TOKEN)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));
        mvc.perform(get(path + "/PO1").header(AUTH, HEAD_TOKEN)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalNilaiDiterima").value(250))
                .andExpect(jsonPath("$.data.detail[0].jumlahDiterima").value(2.5));
        mvc.perform(get(path + "/PO2").header(AUTH, HEAD_TOKEN)).andExpect(status().isNotFound());
        mvc.perform(get(CLAIM_PATH + "/" + adminClaim + "/pengadaan").header(AUTH, HEAD_TOKEN))
                .andExpect(status().isNotFound());
        mvc.perform(get(path + "/PO2").header(AUTH, COORD_TOKEN)).andExpect(status().isOk());
    }

    @Test
    void materialCatalogConsumerCreatesUpdatesAndFailsClosedWithProviderDoubles() throws Exception {
        String budget = budgets.createBudget(new AddBudgetRequestDTO(
                SCHOOL, DATE, DATE, BigDecimal.valueOf(500), BudgetStatus.AKTIF, null)).id();
        String path = "/api/anggaran/" + budget + "/komponen";
        when(catalog.listActiveMaterials())
                .thenReturn(List.of(new MaterialCatalog.MaterialOption(MATERIAL, "Beras", "kg", KITCHEN)));
        mvc.perform(get(path + "/bahan-baku").header(AUTH, ADMIN_TOKEN)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(MATERIAL))
                .andExpect(jsonPath("$.data[0].dapurId").value(KITCHEN));
        String body = """
                {"materialId":"ingredient-fixture","allocatedAmount":100,"maxRate":10,"rateBasis":"TOTAL"}
                """;
        mvc.perform(post(path).header(AUTH, ADMIN_TOKEN).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.componentName").value("Beras"));
        String saved = components.getBudgetComponentsByBudgetId(budget).getFirst().id();
        mvc.perform(get(path + "/" + saved).header(AUTH, ADMIN_TOKEN))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.id").value(saved));
        mvc.perform(put(path + "/" + saved).header(AUTH, ADMIN_TOKEN).contentType(MediaType.APPLICATION_JSON)
                        .content(body.replace("100", "200")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.allocatedAmount").value(200));
        when(catalog.findById(MATERIAL)).thenReturn(Optional.of(new MaterialCatalog.Material("Beras", false)));
        mvc.perform(put(path + "/" + saved).header(AUTH, ADMIN_TOKEN).contentType(MediaType.APPLICATION_JSON)
                        .content(body)).andExpect(status().isBadRequest());
        when(catalog.findById(MATERIAL))
                .thenThrow(new ServiceUnavailableException("Katalog bahan baku tidak tersedia"));
        mvc.perform(post(path).header(AUTH, ADMIN_TOKEN).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isServiceUnavailable());
        assertThat(components.getBudgetComponentsByBudgetId(budget)).singleElement().satisfies(component ->
                assertThat(component.allocatedAmount()).isEqualTo(200));
    }

    @Test
    void internalReadsUseApiKeyAndLocalData() throws Exception {
        String claimId = draft(ADMIN);
        String budgetPath = "/api/internal/anggaran/" + budgetId;
        mvc.perform(get(budgetPath).header(AUTH, ADMIN_TOKEN)).andExpect(status().isUnauthorized());
        mvc.perform(get(budgetPath).header("X-API-KEY", JwtTestTokens.API_KEY)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.anggaran.totalAllocated").value(100))
                .andExpect(jsonPath("$.data.komponen[0].id").value(componentId));
        mvc.perform(get("/api/internal/claim/" + claimId).header("X-API-KEY", JwtTestTokens.API_KEY))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("DRAFT"));
        mvc.perform(get("/api/internal/claim/missing").header("X-API-KEY", JwtTestTokens.API_KEY))
                .andExpect(status().isNotFound());
    }

    @Test
    void validatesAndPersistsMultipleEvidenceDocumentsThroughSubmission() throws Exception {
        String claimId = draft(HEAD);
        String itemId = addItem(HEAD, claimId);
        String path = evidencePath(claimId, itemId);
        mvc.perform(get(path)).andExpect(status().isUnauthorized());
        upload(path, COORD_TOKEN, "receipt.pdf", PDF).andExpect(status().isForbidden());
        upload(path, HEAD_TOKEN, "../receipt.pdf", PDF).andExpect(status().isBadRequest());
        upload(path, HEAD_TOKEN, "receipt.pdf", new byte[129]).andExpect(status().isBadRequest());
        upload(path, HEAD_TOKEN, "receipt.pdf", new byte[] {1, 2, 3}).andExpect(status().isBadRequest());
        assertThat(evidenceCount(itemId)).isZero();

        upload(path, HEAD_TOKEN, "receipt.pdf", PDF).andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.id", org.hamcrest.Matchers.startsWith("BPE")))
                .andExpect(jsonPath("$.data.uploadedBy").value(JwtTestTokens.USER_ID))
                .andExpect(jsonPath("$.data.tipeFile").value("application/pdf"));
        upload(path, HEAD_TOKEN, "second.pdf", PDF).andExpect(status().isCreated());
        String id = jdbc.queryForObject("SELECT min(id) FROM bukti_pengeluaran WHERE claim_item_id = ?",
                String.class, itemId);
        claims.changeStatus(HEAD, claimId, new ChangeClaimStatusRequestDTO(ClaimStatus.DIAJUKAN, null));
        upload(path, HEAD_TOKEN, "late.pdf", PDF).andExpect(status().isConflict());
        assertThat(evidenceCount(itemId)).isEqualTo(2);
        mvc.perform(get(path).header(AUTH, COORD_TOKEN)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.documents.length()").value(2));
        mvc.perform(get(path + "/" + id).header(AUTH, COORD_TOKEN)).andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.data.content").value(Base64.getEncoder().encodeToString(PDF)));
    }

    @Test
    void preventsEvidenceAccessAcrossItemsAndRemovesEvidenceWithItsDraftItem() throws Exception {
        String claimId = draft(ADMIN);
        String itemId = addItem(ADMIN, claimId);
        String path = evidencePath(claimId, itemId);
        mvc.perform(get(path).header(AUTH, HEAD_TOKEN)).andExpect(status().isNotFound());
        upload(evidencePath(draft(ADMIN), itemId), ADMIN_TOKEN, "receipt.pdf", PDF)
                .andExpect(status().isNotFound());
        upload(path, ADMIN_TOKEN, "receipt.pdf", PDF).andExpect(status().isCreated());
        mvc.perform(delete(CLAIM_PATH + "/" + claimId + "/item/" + itemId).header(AUTH, ADMIN_TOKEN))
                .andExpect(status().isOk());
        assertThat(evidenceCount(itemId)).isZero();
    }

    private ResultActions createDraft(String bearer) throws Exception {
        String body = """
                {"anggaranId":"%s","claimDate":"%s"}
                """.formatted(budgetId, DATE);
        return mvc.perform(post(CLAIM_PATH).header(AUTH, bearer).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private String draft(CurrentUser user) {
        return claims.createClaim(user, new AddClaimRequestDTO(budgetId, DATE, null)).id();
    }

    private String addItem(CurrentUser user, String claimId) {
        return claimItems.addItem(user, claimId, new AddClaimItemRequestDTO(
                componentId, "Beras", BigDecimal.ONE, BigDecimal.TEN)).id();
    }

    private static String evidencePath(String claimId, String itemId) {
        return CLAIM_PATH + "/" + claimId + "/item/" + itemId + "/bukti-pengeluaran";
    }

    private ResultActions upload(String path, String bearer, String name, byte[] bytes) throws Exception {
        return mvc.perform(post(path).header(AUTH, bearer).param("namaFile", name)
                .contentType(MediaType.APPLICATION_OCTET_STREAM).content(bytes));
    }

    private Long evidenceCount(String itemId) {
        return jdbc.queryForObject("SELECT count(*) FROM bukti_pengeluaran WHERE claim_item_id = ?",
                Long.class, itemId);
    }
}
