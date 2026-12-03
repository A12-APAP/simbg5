package id.ac.ui.cs.apap.simbg5;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import id.ac.ui.cs.apap.simbg5.client.MaterialCatalog;
import id.ac.ui.cs.apap.simbg5.client.Mbg2Client;
import id.ac.ui.cs.apap.simbg5.client.Mbg3Client;
import id.ac.ui.cs.apap.simbg5.dto.request.budget.AddBudgetRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.request.budgetcomponent.AddBudgetComponentRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.request.claim.AddClaimRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.request.claim.ChangeClaimStatusRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.request.claimitem.AddClaimItemRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.request.paymentinvoice.CreateInvoiceRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.school.SchoolResponseDTO;
import id.ac.ui.cs.apap.simbg5.model.BudgetStatus;
import id.ac.ui.cs.apap.simbg5.model.ClaimStatus;
import id.ac.ui.cs.apap.simbg5.model.RateBasis;
import id.ac.ui.cs.apap.simbg5.security.CurrentUser;
import id.ac.ui.cs.apap.simbg5.security.Role;
import id.ac.ui.cs.apap.simbg5.service.BudgetComponentService;
import id.ac.ui.cs.apap.simbg5.service.BudgetService;
import id.ac.ui.cs.apap.simbg5.service.ClaimItemService;
import id.ac.ui.cs.apap.simbg5.service.ClaimService;
import id.ac.ui.cs.apap.simbg5.service.PaymentInvoiceService;
import id.ac.ui.cs.apap.simbg5.support.JwtTestTokens;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class InvoiceOwnershipIT {

    private static final String INVOICES = "/api/invoice";
    private static final String AUTH = HttpHeaders.AUTHORIZATION;
    private static final String SCHOOL = "SKL0048";
    private static final String KITCHEN = JwtTestTokens.DAPUR_ID;
    private static final LocalDate DATE = LocalDate.of(2026, 11, 26);
    private static final CurrentUser ADMIN = new CurrentUser(
            JwtTestTokens.USER_ID, "admin", "Admin", Role.ADMIN, null);
    private static final CurrentUser HEAD = new CurrentUser("HEAD_A", "head-a", "Kepala A", Role.KEPALA_SPPG, KITCHEN);

    @Autowired
    private BudgetService budgets;
    @Autowired
    private BudgetComponentService components;
    @Autowired
    private ClaimService claims;
    @Autowired
    private ClaimItemService items;
    @Autowired
    private PaymentInvoiceService invoices;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private MockMvc mvc;
    @MockitoBean
    private Mbg2Client mbg2;
    @MockitoBean
    private Mbg3Client mbg3;
    @MockitoBean
    private MaterialCatalog catalog;

    @Test
    void invoiceVisibilityFollowsActualLatestSubmitterAndFailsClosedWithoutHistory() throws Exception {
        var school = new SchoolResponseDTO(SCHOOL, "SD Uji", "SD", "Jalan Uji");
        when(mbg2.listSekolah()).thenReturn(List.of(school));
        when(mbg2.findSekolah(SCHOOL)).thenReturn(Optional.of(school));
        when(mbg3.listSchoolIds(KITCHEN)).thenReturn(Set.of(SCHOOL));
        when(catalog.findById("BHN1")).thenReturn(Optional.of(new MaterialCatalog.Material("Beras", true)));
        String budget = budgets.createBudget(new AddBudgetRequestDTO(SCHOOL, DATE, DATE, BigDecimal.valueOf(100),
                BudgetStatus.AKTIF, null)).id();
        String component = components.addBudgetComponent(budget, new AddBudgetComponentRequestDTO(
                "BHN1", BigDecimal.valueOf(100), BigDecimal.valueOf(100), RateBasis.TOTAL, null)).id();

        String resumed = draft(budget, component, 20);
        change(HEAD, resumed, ClaimStatus.DIAJUKAN, null);
        change(ADMIN, resumed, ClaimStatus.DIVERIFIKASI, null);
        change(ADMIN, resumed, ClaimStatus.DITOLAK, "Perlu koreksi");
        change(HEAD, resumed, ClaimStatus.DRAFT, null);
        String adminInvoice = issue(resumed, ADMIN);

        String own = draft(budget, component, 30);
        String ownInvoice = issue(own, HEAD);
        String historyMissing = draft(budget, component, 40);
        String legacyInvoice = issue(historyMissing, HEAD);
        jdbc.update("delete from claim_status_log where claim_id = ? and status = 'DIAJUKAN'", historyMissing);

        String head = bearer(HEAD.id());
        String peer = bearer("HEAD_B");
        mvc.perform(get(INVOICES).header(AUTH, head)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].invoiceNumber").value(ownInvoice));
        mvc.perform(get(INVOICES + "/" + ownInvoice).header(AUTH, head)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.claimId").value(own));
        mvc.perform(get(INVOICES + "/" + adminInvoice).header(AUTH, head)).andExpect(status().isNotFound());
        mvc.perform(get(INVOICES + "/" + legacyInvoice).header(AUTH, head)).andExpect(status().isNotFound());
        mvc.perform(get(INVOICES + "/" + ownInvoice).header(AUTH, peer)).andExpect(status().isNotFound());
        mvc.perform(get(INVOICES).header(AUTH, peer)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isEmpty());
        mvc.perform(get("/api/home").header(AUTH, head)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.invoiceCount").value(1))
                .andExpect(jsonPath("$.data.totalInvoiceAmount").value(30));
        mvc.perform(get(INVOICES + "/" + legacyInvoice).header(AUTH, JwtTestTokens.bearer("ADMIN")))
                .andExpect(status().isOk());
    }

    private String draft(String budget, String component, long amount) {
        String claim = claims.createClaim(HEAD, new AddClaimRequestDTO(budget, DATE, null)).id();
        items.addItem(HEAD, claim, new AddClaimItemRequestDTO(component, "Beras", BigDecimal.ONE,
                BigDecimal.valueOf(amount)));
        return claim;
    }

    private String issue(String claim, CurrentUser submitter) {
        change(submitter, claim, ClaimStatus.DIAJUKAN, null);
        change(ADMIN, claim, ClaimStatus.DIVERIFIKASI, null);
        change(ADMIN, claim, ClaimStatus.DISETUJUI, null);
        var request = new CreateInvoiceRequestDTO(claim, DATE, DATE.plusDays(1));
        return invoices.createInvoice(ADMIN, request).invoiceNumber();
    }

    private void change(CurrentUser actor, String claim, ClaimStatus status, String reason) {
        claims.changeStatus(actor, claim, new ChangeClaimStatusRequestDTO(status, reason));
    }

    private static String bearer(String id) {
        var claims = JwtTestTokens.claims("KEPALA_SPPG");
        claims.put("sub", id);
        return JwtTestTokens.bearer(claims);
    }
}
