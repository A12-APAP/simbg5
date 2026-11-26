package id.ac.ui.cs.apap.simbg5;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import id.ac.ui.cs.apap.simbg5.client.MaterialCatalog;
import id.ac.ui.cs.apap.simbg5.client.Mbg2Client;
import id.ac.ui.cs.apap.simbg5.dto.AddBudgetComponentRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.AddBudgetRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.ClaimDtos.AddClaimItemRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.ClaimDtos.AddClaimRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.ClaimDtos.ChangeClaimStatusRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.InvoiceDtos.CancelInvoiceRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.InvoiceDtos.CreateInvoiceRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.InvoiceDtos.RecordPaymentRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.SchoolResponseDTO;
import id.ac.ui.cs.apap.simbg5.exception.ConflictException;
import id.ac.ui.cs.apap.simbg5.model.BudgetStatus;
import id.ac.ui.cs.apap.simbg5.model.ClaimStatus;
import id.ac.ui.cs.apap.simbg5.model.InvoiceStatus;
import id.ac.ui.cs.apap.simbg5.model.RateBasis;
import id.ac.ui.cs.apap.simbg5.security.CurrentUser;
import id.ac.ui.cs.apap.simbg5.security.Role;
import id.ac.ui.cs.apap.simbg5.service.BudgetComponentService;
import id.ac.ui.cs.apap.simbg5.service.BudgetService;
import id.ac.ui.cs.apap.simbg5.service.ClaimService;
import id.ac.ui.cs.apap.simbg5.service.InvoiceService;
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
    private InvoiceService invoices;
    @Autowired
    private MockMvc mvc;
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

    private String approveClaim() {
        String budget = budgets.createBudget(new AddBudgetRequestDTO(SCHOOL, DATE, DATE, BigDecimal.valueOf(100),
                BudgetStatus.AKTIF, null)).id();
        var request = new AddBudgetComponentRequestDTO(MATERIAL, BigDecimal.valueOf(100),
                BigDecimal.valueOf(100), RateBasis.TOTAL, null);
        String component = components.addBudgetComponent(budget, request).id();
        String claim = claims.createClaim(ADMIN, new AddClaimRequestDTO(budget, DATE, null)).id();
        claims.addItem(ADMIN, claim, new AddClaimItemRequestDTO(component, "Beras", BigDecimal.ONE,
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
