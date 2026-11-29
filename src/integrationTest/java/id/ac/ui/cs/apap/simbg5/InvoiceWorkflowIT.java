package id.ac.ui.cs.apap.simbg5;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import id.ac.ui.cs.apap.simbg5.client.MaterialCatalog;
import id.ac.ui.cs.apap.simbg5.client.Mbg2Client;
import id.ac.ui.cs.apap.simbg5.dto.request.budgetcomponent.AddBudgetComponentRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.request.budget.AddBudgetRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.request.claimitem.AddClaimItemRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.request.claim.AddClaimRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.request.claim.ChangeClaimStatusRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.request.paymentinvoice.CancelInvoiceRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.request.paymentinvoice.CreateInvoiceRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.request.paymentinvoice.RecordPaymentRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.school.SchoolResponseDTO;
import id.ac.ui.cs.apap.simbg5.exception.ConflictException;
import id.ac.ui.cs.apap.simbg5.model.BudgetStatus;
import id.ac.ui.cs.apap.simbg5.model.ClaimStatus;
import id.ac.ui.cs.apap.simbg5.model.InvoiceStatus;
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
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class InvoiceWorkflowIT {

    private static final LocalDate DATE = LocalDate.of(2026, 11, 26);
    private static final CurrentUser ADMIN =
            new CurrentUser(JwtTestTokens.USER_ID, "admin", "Admin", Role.ADMIN, null);
    private static final String MATERIAL = "material";
    private static final String SCHOOL = "SKL0001";

    @Autowired
    private BudgetService budgets;
    @Autowired
    private BudgetComponentService components;
    @Autowired
    private ClaimService claims;

    @Autowired
    private ClaimItemService claimItems;
    @Autowired
    private PaymentInvoiceService invoices;
    @Autowired
    private MockMvc mvc;
    @Autowired
    private PlatformTransactionManager transactions;
    @MockitoBean
    private MaterialCatalog catalog;
    @MockitoBean
    private Mbg2Client mbg2;

    @BeforeEach
    void providerFixtures() {
        when(catalog.findById(MATERIAL)).thenReturn(Optional.of(new MaterialCatalog.Material("Beras", true)));
        var school = new SchoolResponseDTO(SCHOOL, "SD", "SD", "Jalan");
        when(mbg2.findSekolah(SCHOOL)).thenReturn(Optional.of(school));
        when(mbg2.listSekolah()).thenReturn(List.of(school));
    }

    @Test
    void preservesInvoiceIdWhenCancelledAndRestartsNumberInASeparateYear() {
        String claim = approveClaim();
        var request = new CreateInvoiceRequestDTO(claim, DATE, DATE.plusDays(1));
        var current = invoices.createInvoice(ADMIN, request);
        assertThat(current.invoiceNumber()).matches("INV-MBG-2026-[0-9]{4}");
        assertThat(current.totalAmount()).isEqualTo(100);
        var cancelled = invoices.cancelInvoice(ADMIN, current.invoiceNumber(), new CancelInvoiceRequestDTO("Batal"));
        assertThat(cancelled.status()).isEqualTo(InvoiceStatus.DIBATALKAN);
        assertThatThrownBy(() -> invoices.createInvoice(ADMIN, request)).isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> invoices.recordPayment(ADMIN, current.invoiceNumber(), payment(1, "REF")))
                .isInstanceOf(ConflictException.class);

        LocalDate nextYear = DATE.plusYears(1);
        var restarted = invoices.createInvoice(ADMIN,
                new CreateInvoiceRequestDTO(approveClaim(), nextYear, nextYear.plusDays(1)));
        assertThat(restarted.invoiceNumber()).isEqualTo("INV-MBG-2027-0001");
    }

    @Test
    void competingIssuanceAndPaymentsPreserveConstraints() throws Exception {
        String claim = approveClaim();
        var request = new CreateInvoiceRequestDTO(claim, DATE, DATE.plusDays(1));
        race(() -> invoices.createInvoice(ADMIN, request), () -> invoices.createInvoice(ADMIN, request));
        String number = invoices.getAllInvoices(ADMIN).stream().filter(i -> i.claimId().equals(claim))
                .findFirst().orElseThrow().invoiceNumber();

        race(() -> invoices.recordPayment(ADMIN, number, payment(60, "A")),
                () -> invoices.recordPayment(ADMIN, number, payment(60, "B")));
        var detail = invoices.getInvoiceByNumber(ADMIN, number);
        assertThat(detail.status()).isEqualTo(InvoiceStatus.DIBAYAR_SEBAGIAN);
        assertThat(detail.paidAmount()).isEqualTo(60);
        assertThat(detail.payments()).singleElement().satisfies(payment -> {
            assertThat(payment.recordedBy()).isEqualTo(ADMIN.id());
            assertThatThrownBy(() -> invoices.recordPayment(ADMIN, number, payment(1, payment.transactionReference())))
                    .isInstanceOf(ConflictException.class);
        });
        assertThat(invoices.getInvoiceByNumber(ADMIN, number)).isEqualTo(detail);
        assertThat(invoices.recordPayment(ADMIN, number, payment(40, "FINAL")).status())
                .isEqualTo(InvoiceStatus.LUNAS);
    }

    @Test
    void protectsDashboardStatisticsAndInvoiceWritesByRole() throws Exception {
        String auth = HttpHeaders.AUTHORIZATION;
        String head = JwtTestTokens.bearer("KEPALA_SPPG");
        mvc.perform(get("/api/home")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/home").header(auth, head)).andExpect(status().isOk());
        mvc.perform(get("/api/invoice/statistik").header(auth, head)).andExpect(status().isForbidden());
        mvc.perform(get("/api/invoice/statistik").header(auth, JwtTestTokens.bearer("ADMIN")))
                .andExpect(status().isOk());
        mvc.perform(post("/api/invoice").header(auth, head).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"claimId\":\"CLM1\",\"invoiceDate\":\"2026-11-26\",\"dueDate\":\"2026-11-27\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void returnsPersistedInvoiceStateThroughPublicRoutes() throws Exception {
        String auth = JwtTestTokens.bearer("ADMIN");
        String root = "/api/invoice";
        String claimId = approveClaim();
        mvc.perform(post(root).header(HttpHeaders.AUTHORIZATION, auth).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {"claimId":"%s","invoiceDate":"2026-11-26","dueDate":"2026-11-27"}
                            """.formatted(claimId)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.claimId").value(claimId));
        var issued = invoices.getAllInvoices(ADMIN).stream()
                .filter(i -> i.claimId().equals(claimId)).findFirst().orElseThrow();
        String path = root + "/" + issued.invoiceNumber();
        mvc.perform(get(root).header(HttpHeaders.AUTHORIZATION, auth)).andExpect(status().isOk());
        mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, auth)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("BELUM_DIBAYAR"));
        mvc.perform(post(path + "/pembayaran").header(HttpHeaders.AUTHORIZATION, auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {"amount":1,"paymentDate":"2026-11-26","transactionReference":"audit-pay"}
                            """))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.paidAmount").value(1));
        mvc.perform(patch(path + "/batal").header(HttpHeaders.AUTHORIZATION, auth)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Audit\"}"))
                .andExpect(status().isConflict());
        assertThat(invoices.getInvoiceByNumber(ADMIN, issued.invoiceNumber()).paidAmount()).isEqualTo(1);
        var unpaid = invoices.createInvoice(ADMIN, new CreateInvoiceRequestDTO(
                approveClaim(), DATE, DATE.plusDays(1)));
        mvc.perform(patch(root + "/" + unpaid.invoiceNumber() + "/batal").header(HttpHeaders.AUTHORIZATION, auth)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Audit\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("DIBATALKAN"));
    }

    @Test
    void historyAndPaymentLedgerRollBackWithTheParentTransaction() {
        var claim = claims.getClaimById(ADMIN, approveClaim());
        var invoice = invoices.createInvoice(ADMIN,
                new CreateInvoiceRequestDTO(claim.id(), DATE, DATE.plusDays(1)));
        var draft = claims.createClaim(ADMIN, new AddClaimRequestDTO(claim.anggaranId(), DATE, null));

        new TransactionTemplate(transactions).executeWithoutResult(transaction -> {
            claims.changeStatus(ADMIN, draft.id(), new ChangeClaimStatusRequestDTO(ClaimStatus.DIBATALKAN, null));
            invoices.recordPayment(ADMIN, invoice.invoiceNumber(), payment(25, "ROLLBACK"));
            transaction.setRollbackOnly();
        });

        var restoredDraft = claims.getClaimById(ADMIN, draft.id());
        assertThat(restoredDraft.status()).isEqualTo(ClaimStatus.DRAFT);
        assertThat(restoredDraft.statusHistory()).isEqualTo(draft.statusHistory());
        var restoredInvoice = invoices.getInvoiceByNumber(ADMIN, invoice.invoiceNumber());
        assertThat(restoredInvoice.payments()).isEmpty();
        assertThat(restoredInvoice.remainingAmount()).isEqualTo(100);
        assertThat(invoices.recordPayment(ADMIN, invoice.invoiceNumber(), payment(25, "ROLLBACK")).paidAmount())
                .isEqualTo(25);
    }

    @Test
    void internalBudgetAndRealizationUseSchoolPeriodAndActualPayments() throws Exception {
        String reportSchool = "SKL-REPORT";
        when(mbg2.findSekolah(reportSchool)).thenReturn(Optional.of(
                new SchoolResponseDTO(reportSchool, "SD Report", "SD", "Alamat")));
        var claim = claims.getClaimById(ADMIN, approveClaim(reportSchool));
        var invoice = invoices.createInvoice(ADMIN,
                new CreateInvoiceRequestDTO(claim.id(), DATE, DATE.plusDays(2)));
        invoices.recordPayment(ADMIN, invoice.invoiceNumber(), payment(30, "IN-PERIOD"));
        invoices.recordPayment(ADMIN, invoice.invoiceNumber(),
                new RecordPaymentRequestDTO(BigDecimal.valueOf(20), DATE.plusDays(1), "OUTSIDE-PERIOD"));

        String key = "X-API-KEY";
        String list = "/api/internal/anggaran";
        String realized = "/api/internal/serapan";
        mvc.perform(get(list)).andExpect(status().isUnauthorized());
        mvc.perform(get(realized).header(key, "invalid")).andExpect(status().isUnauthorized());
        mvc.perform(get(list).header(key, JwtTestTokens.API_KEY).param("sekolahId", reportSchool)
                        .param("tanggalAwal", DATE.toString()).param("tanggalAkhir", DATE.toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].id").value(claim.anggaranId()))
                .andExpect(jsonPath("$.data[0].totalAllocated").value(100));
        mvc.perform(get(realized).header(key, JwtTestTokens.API_KEY).param("sekolahId", reportSchool)
                        .param("tanggalAwal", DATE.toString()).param("tanggalAkhir", DATE.toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value(200))
                .andExpect(jsonPath("$.data.totalAnggaran").value(100))
                .andExpect(jsonPath("$.data.totalAlokasi").value(100))
                .andExpect(jsonPath("$.data.realisasiAnggaran").value(30))
                .andExpect(jsonPath("$.data.sisaAnggaran").value(70))
                .andExpect(jsonPath("$.data.persentaseSerapan").value(30));
        mvc.perform(get(realized).header(key, JwtTestTokens.API_KEY).param("sekolahId", "missing"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.realisasiAnggaran").value(0));
        mvc.perform(get(list).header(key, JwtTestTokens.API_KEY)
                        .param("tanggalAwal", DATE.plusDays(1).toString()).param("tanggalAkhir", DATE.toString()))
                .andExpect(status().isBadRequest());
    }

    private String approveClaim() {
        return approveClaim(SCHOOL);
    }

    private String approveClaim(String schoolId) {
        String budget = budgets.createBudget(new AddBudgetRequestDTO(schoolId, DATE, DATE, BigDecimal.valueOf(100),
                BudgetStatus.AKTIF, null)).id();
        var request = new AddBudgetComponentRequestDTO(MATERIAL, BigDecimal.valueOf(100),
                BigDecimal.valueOf(100), RateBasis.TOTAL, null);
        String component = components.addBudgetComponent(budget, request).id();
        String claim = claims.createClaim(ADMIN, new AddClaimRequestDTO(budget, DATE, null)).id();
        claimItems.addItem(ADMIN, claim, new AddClaimItemRequestDTO(component, "Beras", BigDecimal.ONE,
                BigDecimal.valueOf(100)));
        for (var state : List.of(ClaimStatus.DIAJUKAN, ClaimStatus.DIVERIFIKASI, ClaimStatus.DISETUJUI)) {
            claims.changeStatus(ADMIN, claim, new ChangeClaimStatusRequestDTO(state, null));
        }
        return claim;
    }

    private static RecordPaymentRequestDTO payment(long amount, String reference) {
        return new RecordPaymentRequestDTO(BigDecimal.valueOf(amount), DATE, reference);
    }

    private static void race(Callable<?> first, Callable<?> second) throws Exception {
        var start = new CyclicBarrier(2);
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var left = pool.submit(() -> attempt(first, start));
            var right = pool.submit(() -> attempt(second, start));
            assertThat(List.of(left.get(10, TimeUnit.SECONDS), right.get(10, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(true, false);
        }
    }

    private static boolean attempt(Callable<?> action, CyclicBarrier start) throws Exception {
        start.await(5, TimeUnit.SECONDS);
        try {
            action.call();
            return true;
        } catch (ConflictException ex) {
            return false;
        }
    }
}
