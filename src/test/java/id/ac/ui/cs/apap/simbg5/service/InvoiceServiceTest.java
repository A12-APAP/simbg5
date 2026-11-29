package id.ac.ui.cs.apap.simbg5.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import id.ac.ui.cs.apap.simbg5.dto.response.claim.ClaimDetailResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.request.paymentinvoice.CancelInvoiceRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.request.paymentinvoice.CreateInvoiceRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.request.paymentinvoice.RecordPaymentRequestDTO;
import id.ac.ui.cs.apap.simbg5.exception.BadRequestException;
import id.ac.ui.cs.apap.simbg5.exception.ConflictException;
import id.ac.ui.cs.apap.simbg5.exception.NotFoundException;
import id.ac.ui.cs.apap.simbg5.model.Claim;
import id.ac.ui.cs.apap.simbg5.model.ClaimStatus;
import id.ac.ui.cs.apap.simbg5.repository.ledger.InvoicePayment;
import id.ac.ui.cs.apap.simbg5.model.InvoiceStatus;
import id.ac.ui.cs.apap.simbg5.model.PaymentInvoice;
import id.ac.ui.cs.apap.simbg5.repository.ClaimRepository;
import id.ac.ui.cs.apap.simbg5.repository.numbering.InvoiceNumberRepository;
import id.ac.ui.cs.apap.simbg5.repository.ledger.InvoicePaymentRepository;
import id.ac.ui.cs.apap.simbg5.repository.PaymentInvoiceRepository;
import id.ac.ui.cs.apap.simbg5.repository.SequenceIdGenerator;
import id.ac.ui.cs.apap.simbg5.security.CurrentUser;
import id.ac.ui.cs.apap.simbg5.security.Role;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class InvoiceServiceTest {

    private static final CurrentUser ADMIN = new CurrentUser("ADMIN", "admin", "Admin", Role.ADMIN, null);
    private static final CurrentUser HEAD = new CurrentUser("HEAD", "head", "Head", Role.KEPALA_SPPG, null);
    private static final LocalDate DATE = LocalDate.of(2026, 11, 26);
    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-11-26T08:00:00+07:00");
    private static final String NUMBER = "INV-MBG-2026-0001";
    private final PaymentInvoiceRepository invoices = mock(PaymentInvoiceRepository.class);
    private final InvoicePaymentRepository payments = mock(InvoicePaymentRepository.class);
    private final ClaimRepository claims = mock(ClaimRepository.class);
    private final BudgetService budgets = mock(BudgetService.class);
    private final InvoiceNumberRepository numbers = mock(InvoiceNumberRepository.class);
    private final SequenceIdGenerator ids = mock(SequenceIdGenerator.class);
    private final ClaimService claimService = mock(ClaimService.class);
    private final PaymentInvoiceService service = new PaymentInvoiceServiceImpl(
            invoices, payments, claims, budgets, numbers, ids, claimService,
            Clock.fixed(NOW.toInstant(), NOW.getOffset()));
    private final Claim claim = new Claim("CLM1", "ANG1", DATE, null, ADMIN.id(), NOW);
    private PaymentInvoice invoice;

    @BeforeEach
    void storedInvoice() {
        claim.recalculate(100L, NOW);
        invoice = new PaymentInvoice(NUMBER, claim, DATE, DATE.plusDays(1), NOW);
        var detail = mock(ClaimDetailResponseDTO.class);
        when(detail.id()).thenReturn(claim.getId());
        when(detail.claimDate()).thenReturn(DATE);
        when(detail.items()).thenReturn(List.of());
        when(claimService.getClaimForInvoice(ADMIN, claim.getId())).thenReturn(detail);
        when(invoices.findByNumberForUpdate(NUMBER)).thenReturn(Optional.of(invoice));
        when(invoices.findById(NUMBER)).thenReturn(Optional.of(invoice));
        when(invoices.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(claims.findBudgetId(claim.getId())).thenReturn(Optional.of("ANG1"));
        when(claims.findById(claim.getId())).thenReturn(Optional.of(claim));
        when(budgets.lockBudget("ANG1"))
                .thenReturn(mock(id.ac.ui.cs.apap.simbg5.model.Budget.class));
        when(numbers.nextInvoiceNumber(2026)).thenReturn(NUMBER);
    }

    @Test
    void issuesOnlyOnceFromAnApprovedClaimWithValidDates() {
        var request = new CreateInvoiceRequestDTO(claim.getId(), DATE, DATE.plusDays(1));
        assertThatThrownBy(() -> service.createInvoice(ADMIN, new CreateInvoiceRequestDTO(claim.getId(), DATE, DATE)))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.createInvoice(ADMIN, request)).isInstanceOf(ConflictException.class);
        claim.approve(ADMIN.id(), NOW);
        var issued = service.createInvoice(ADMIN, request);
        assertThat(issued.status()).isEqualTo(InvoiceStatus.BELUM_DIBAYAR);
        assertThat(issued.totalAmount()).isEqualTo(100);
        assertThat(issued.invoiceNumber()).isEqualTo(NUMBER);
        verify(claimService).validateReservation(claim);
        when(invoices.existsByClaim_Id(claim.getId())).thenReturn(true);
        assertThatThrownBy(() -> service.createInvoice(ADMIN, request)).isInstanceOf(ConflictException.class);
    }

    @Test
    void rejectsYearsOutsideTheInvoiceNumberFormatBeforeLocking() {
        var unsupportedDate = LocalDate.of(10000, 1, 1);
        var request = new CreateInvoiceRequestDTO(claim.getId(), unsupportedDate, unsupportedDate.plusDays(1));
        assertThatThrownBy(() -> service.createInvoice(ADMIN, request)).isInstanceOf(BadRequestException.class)
                .hasMessageContaining("0001 dan 9999");
        org.mockito.Mockito.verifyNoInteractions(budgets, numbers);
    }

    @Test
    void derivesStatusAndRejectsInvalidPaymentsDuplicatesAndOverpayment() {
        var first = new InvoicePayment("IPY1", NUMBER, 30, DATE, "REF", ADMIN.id(), NOW);
        var second = new InvoicePayment("IPY2", NUMBER, 70, DATE, "NEXT", ADMIN.id(), NOW);
        when(payments.findByInvoiceNumberOrderByRecordedAtAscIdAsc(NUMBER))
                .thenReturn(List.of(first), List.of(first), List.of(first, second));
        when(payments.existsByInvoiceNumberAndTransactionReference(NUMBER, "REF")).thenReturn(true);
        assertThatThrownBy(() -> service.recordPayment(ADMIN, NUMBER, payment("0", "NEXT")))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.recordPayment(ADMIN, NUMBER, payment("1.5", "NEXT")))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.recordPayment(ADMIN, NUMBER, payment("1", " REF ")))
                .isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> service.recordPayment(ADMIN, NUMBER, payment("71", "NEXT")))
                .isInstanceOf(ConflictException.class);
        var result = service.recordPayment(ADMIN, NUMBER, payment("70", "NEXT"));
        assertThat(result.status()).isEqualTo(InvoiceStatus.LUNAS);
        assertThat(result.remainingAmount()).isZero();
        assertThat(result.payments()).hasSize(2);
    }

    @Test
    void cancelsOnlyBeforePaymentAndPreservesActorAndReason() {
        var request = new CancelInvoiceRequestDTO(" duplicate ");
        var paid = new InvoicePayment("IPY1", NUMBER, 20, DATE, "REF", ADMIN.id(), NOW);
        when(payments.findByInvoiceNumberOrderByRecordedAtAscIdAsc(NUMBER))
                .thenReturn(List.of(paid), List.of(paid), List.of());
        assertThat(service.getInvoiceByNumber(ADMIN, NUMBER).status()).isEqualTo(InvoiceStatus.DIBAYAR_SEBAGIAN);
        assertThatThrownBy(() -> service.cancelInvoice(ADMIN, NUMBER, request)).isInstanceOf(ConflictException.class);
        var cancelled = service.cancelInvoice(ADMIN, NUMBER, request);
        assertThat(cancelled.status()).isEqualTo(InvoiceStatus.DIBATALKAN);
        assertThat(cancelled.cancelledBy()).isEqualTo(ADMIN.id());
        assertThat(cancelled.cancelledAt()).isEqualTo(NOW);
        assertThat(cancelled.cancellationReason()).isEqualTo("duplicate");
        assertThatThrownBy(() -> service.recordPayment(ADMIN, NUMBER, payment("1", "NEXT")))
                .isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> service.getInvoiceByNumber(HEAD, NUMBER)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void listsInvoicesAndSeparatesStatisticsByYearMonthUsingExactTotals() {
        claim.recalculate(Long.MAX_VALUE, NOW);
        var first = new PaymentInvoice(NUMBER, claim, DATE, DATE.plusDays(1), NOW);
        var previousYear = DATE.minusYears(1);
        var second = new PaymentInvoice("INV-MBG-2025-0001", claim, previousYear, previousYear.plusDays(1), NOW);
        when(invoices.findAllByOrderByCreatedAtDescInvoiceNumberDesc()).thenReturn(List.of(first));
        when(invoices.findAll()).thenReturn(List.of(first, second));
        when(claims.findAll()).thenReturn(List.of(claim, claim));
        assertThat(service.getAllInvoices(ADMIN)).extracting(row -> row.status())
                .containsExactly(InvoiceStatus.BELUM_DIBAYAR);
        assertThat(service.getAllInvoices(HEAD)).isEmpty();
        var stats = service.getStatistics();
        assertThat(stats.invoiceStatistics()).extracting(row -> row.status()).containsExactly("2025-11", "2026-11");
        BigInteger totalClaims = BigInteger.valueOf(Long.MAX_VALUE).shiftLeft(1);
        assertThat(stats.claimsByStatus()).filteredOn(row -> row.status() == ClaimStatus.DRAFT).singleElement()
                .satisfies(row -> assertThat(row.totalAmount()).isEqualTo(totalClaims));
    }

    private static RecordPaymentRequestDTO payment(String amount, String reference) {
        return new RecordPaymentRequestDTO(new BigDecimal(amount), DATE, reference);
    }
}
