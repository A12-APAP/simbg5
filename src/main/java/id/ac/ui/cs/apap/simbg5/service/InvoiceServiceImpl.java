package id.ac.ui.cs.apap.simbg5.service;

import id.ac.ui.cs.apap.simbg5.config.TimeConfig;
import id.ac.ui.cs.apap.simbg5.dto.InvoiceDtos.CancelInvoiceRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.InvoiceDtos.ClaimStatusStatisticDTO;
import id.ac.ui.cs.apap.simbg5.dto.InvoiceDtos.CreateInvoiceRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.InvoiceDtos.InvoiceDetailResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.InvoiceDtos.InvoicePaymentResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.InvoiceDtos.InvoicePeriodStatisticDTO;
import id.ac.ui.cs.apap.simbg5.dto.InvoiceDtos.InvoiceResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.InvoiceDtos.InvoiceStatisticResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.InvoiceDtos.RecordPaymentRequestDTO;
import id.ac.ui.cs.apap.simbg5.exception.BadRequestException;
import id.ac.ui.cs.apap.simbg5.exception.ConflictException;
import id.ac.ui.cs.apap.simbg5.exception.NotFoundException;
import id.ac.ui.cs.apap.simbg5.model.Claim;
import id.ac.ui.cs.apap.simbg5.model.ClaimStatus;
import id.ac.ui.cs.apap.simbg5.model.InvoicePayment;
import id.ac.ui.cs.apap.simbg5.model.PaymentInvoice;
import id.ac.ui.cs.apap.simbg5.repository.BudgetRepository;
import id.ac.ui.cs.apap.simbg5.repository.ClaimRepository;
import id.ac.ui.cs.apap.simbg5.repository.InvoiceNumberRepository;
import id.ac.ui.cs.apap.simbg5.repository.InvoicePaymentRepository;
import id.ac.ui.cs.apap.simbg5.repository.PaymentInvoiceRepository;
import id.ac.ui.cs.apap.simbg5.repository.SequenceIdGenerator;
import id.ac.ui.cs.apap.simbg5.security.CurrentUser;
import id.ac.ui.cs.apap.simbg5.security.Role;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.List;
import java.util.TreeMap;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InvoiceServiceImpl implements InvoiceService {

    private final PaymentInvoiceRepository invoiceRepository;
    private final InvoicePaymentRepository paymentRepository;
    private final ClaimRepository claimRepository;
    private final BudgetRepository budgetRepository;
    private final InvoiceNumberRepository invoiceNumbers;
    private final SequenceIdGenerator ids;
    private final ClaimFinancialIntegrity financialIntegrity;
    private final ClaimService claimService;
    private final Clock clock;

    public InvoiceServiceImpl(PaymentInvoiceRepository invoiceRepository, InvoicePaymentRepository paymentRepository,
                              ClaimRepository claimRepository, BudgetRepository budgetRepository,
                              InvoiceNumberRepository invoiceNumbers, SequenceIdGenerator ids,
                              ClaimFinancialIntegrity financialIntegrity, ClaimService claimService, Clock clock) {
        this.invoiceRepository = invoiceRepository;
        this.paymentRepository = paymentRepository;
        this.claimRepository = claimRepository;
        this.budgetRepository = budgetRepository;
        this.invoiceNumbers = invoiceNumbers;
        this.ids = ids;
        this.financialIntegrity = financialIntegrity;
        this.claimService = claimService;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public List<InvoiceResponseDTO> getAllInvoices(CurrentUser user) {
        List<PaymentInvoice> invoices = user.hasRole(Role.KEPALA_SPPG)
                ? invoiceRepository.findByClaim_SubmittedByOrderByCreatedAtDescInvoiceNumberDesc(user.id())
                : invoiceRepository.findAllByOrderByCreatedAtDescInvoiceNumberDesc();
        if (invoices.isEmpty()) {
            return List.of();
        }
        var numbers = invoices.stream().map(PaymentInvoice::getInvoiceNumber).toList();
        var paidByNumber = paymentRepository.getPaymentTotals(numbers).stream().collect(Collectors.toMap(
                InvoicePaymentRepository.PaymentTotal::getInvoiceNumber,
                InvoicePaymentRepository.PaymentTotal::getPaidAmount));
        return invoices.stream().map(invoice -> {
            long paidAmount = paidByNumber.getOrDefault(invoice.getInvoiceNumber(), 0L);
            return new InvoiceResponseDTO(invoice.getInvoiceNumber(), invoice.getClaim().getId(),
                    invoice.getInvoiceDate(), invoice.getDueDate(), invoice.getTotalAmount(), paidAmount,
                    Math.subtractExact(invoice.getTotalAmount(), paidAmount), invoice.getStatus(paidAmount));
        }).toList();
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public InvoiceDetailResponseDTO getInvoiceByNumber(CurrentUser user, String invoiceNumber) {
        PaymentInvoice invoice = invoiceRepository.findById(invoiceNumber)
                .filter(row -> !user.hasRole(Role.KEPALA_SPPG) || user.id().equals(row.getClaim().getSubmittedBy()))
                .orElseThrow(InvoiceServiceImpl::invoiceNotFound);
        return toResponse(user, invoice, paymentRepository.findByInvoiceNumberOrderByRecordedAtAscIdAsc(invoiceNumber));
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public InvoiceDetailResponseDTO createInvoice(CurrentUser user, CreateInvoiceRequestDTO request) {
        if (!request.dueDate().isAfter(request.invoiceDate())) {
            throw new BadRequestException("Tanggal jatuh tempo harus setelah tanggal invoice");
        }
        int year = request.invoiceDate().getYear();
        if (year < 1 || year > 9999) {
            throw new BadRequestException("Tahun invoice harus berada di antara 0001 dan 9999");
        }

        String claimId = request.claimId();
        String budgetId = claimRepository.findBudgetId(claimId)
                .orElseThrow(() -> new NotFoundException("Klaim tidak ditemukan"));
        budgetRepository.findByIdForUpdate(budgetId)
                .orElseThrow(() -> new NotFoundException("Anggaran tidak ditemukan"));
        Claim claim = claimRepository.findById(claimId)
                .orElseThrow(() -> new NotFoundException("Klaim tidak ditemukan"));
        if (claim.getStatus() != ClaimStatus.DISETUJUI || claim.getTotalAmount() <= 0) {
            throw new ConflictException("Invoice hanya dapat dibuat untuk klaim yang disetujui dan bernilai positif");
        }
        if (invoiceRepository.existsByClaim_Id(claimId)) {
            throw new ConflictException("Klaim ini sudah memiliki invoice");
        }
        financialIntegrity.validateReservation(claim);

        PaymentInvoice invoice = new PaymentInvoice(invoiceNumbers.nextInvoiceNumber(year), claim,
                request.invoiceDate(), request.dueDate(), now());
        return toResponse(user, invoiceRepository.saveAndFlush(invoice), List.of());
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public InvoiceDetailResponseDTO recordPayment(CurrentUser user, String invoiceNumber,
                                                   RecordPaymentRequestDTO request) {
        long amount = paymentAmount(request.amount());
        String reference = request.transactionReference().strip();
        PaymentInvoice invoice = lockInvoice(invoiceNumber);
        requireOpenInvoice(invoice);
        if (paymentRepository.existsByInvoiceNumberAndTransactionReference(invoiceNumber, reference)) {
            throw new ConflictException("Referensi pembayaran sudah digunakan untuk invoice ini");
        }

        List<InvoicePayment> payments = paymentRepository.findByInvoiceNumberOrderByRecordedAtAscIdAsc(invoiceNumber);
        long available = Math.subtractExact(invoice.getTotalAmount(), getPaidAmount(payments));
        if (amount > available) {
            throw new ConflictException("Nominal pembayaran melebihi sisa tagihan");
        }
        String id = ids.next("IPY", "invoice_payment_id_seq");
        paymentRepository.saveAndFlush(new InvoicePayment(id, invoiceNumber, amount, request.paymentDate(),
                reference, user.id(), now()));
        return toResponse(user, invoice, paymentRepository.findByInvoiceNumberOrderByRecordedAtAscIdAsc(invoiceNumber));
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public InvoiceDetailResponseDTO cancelInvoice(CurrentUser user, String invoiceNumber,
                                                   CancelInvoiceRequestDTO request) {
        PaymentInvoice invoice = lockInvoice(invoiceNumber);
        requireOpenInvoice(invoice);
        List<InvoicePayment> payments = paymentRepository.findByInvoiceNumberOrderByRecordedAtAscIdAsc(invoiceNumber);
        if (!payments.isEmpty()) {
            throw new ConflictException("Invoice yang sudah memiliki pembayaran tidak dapat dibatalkan");
        }
        invoice.cancel(user.id(), request.reason().strip(), now());
        return toResponse(user, invoice, payments);
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public InvoiceStatisticResponseDTO getStatistics() {
        var claimsByStatus = claimRepository.findAll().stream().collect(Collectors.groupingBy(Claim::getStatus));
        List<ClaimStatusStatisticDTO> claimStatistics = Arrays.stream(ClaimStatus.values()).map(status -> {
            List<Claim> claims = claimsByStatus.getOrDefault(status, List.of());
            BigInteger total = claims.stream().map(Claim::getTotalAmount).map(BigInteger::valueOf)
                    .reduce(BigInteger.ZERO, BigInteger::add);
            return new ClaimStatusStatisticDTO(status, claims.size(), total);
        }).toList();

        var invoicesByMonth = invoiceRepository.findAll().stream().collect(Collectors.groupingBy(
                invoice -> YearMonth.from(invoice.getInvoiceDate()), TreeMap::new, Collectors.toList()));
        var invoiceStatistics = invoicesByMonth.entrySet().stream().map(entry -> {
            BigInteger total = entry.getValue().stream().map(PaymentInvoice::getTotalAmount).map(BigInteger::valueOf)
                    .reduce(BigInteger.ZERO, BigInteger::add);
            return new InvoicePeriodStatisticDTO(entry.getKey().toString(), entry.getValue().size(), total);
        }).toList();
        return new InvoiceStatisticResponseDTO(claimStatistics, invoiceStatistics);
    }

    private PaymentInvoice lockInvoice(String invoiceNumber) {
        return invoiceRepository.findByNumberForUpdate(invoiceNumber).orElseThrow(InvoiceServiceImpl::invoiceNotFound);
    }

    private static NotFoundException invoiceNotFound() {
        return new NotFoundException("Invoice tidak ditemukan");
    }

    private static void requireOpenInvoice(PaymentInvoice invoice) {
        if (invoice.getCancelledAt() != null) {
            throw new ConflictException("Invoice sudah dibatalkan");
        }
    }

    private static long paymentAmount(BigDecimal requested) {
        try {
            long amount = requested.longValueExact();
            if (amount > 0) {
                return amount;
            }
        } catch (ArithmeticException ex) {
            throw new BadRequestException("Nominal pembayaran harus berupa Rupiah bulat dalam rentang yang didukung");
        }
        throw new BadRequestException("Nominal pembayaran harus lebih besar dari nol");
    }

    private static long getPaidAmount(List<InvoicePayment> payments) {
        return payments.stream().mapToLong(InvoicePayment::getAmount).reduce(0L, Math::addExact);
    }

    private InvoiceDetailResponseDTO toResponse(CurrentUser user, PaymentInvoice invoice,
                                                List<InvoicePayment> payments) {
        var claim = claimService.getClaimById(user, invoice.getClaim().getId());
        long paidAmount = getPaidAmount(payments);
        var paymentHistory = payments.stream().map(payment -> new InvoicePaymentResponseDTO(payment.getId(),
                payment.getAmount(), payment.getPaymentDate(), payment.getTransactionReference(),
                payment.getRecordedBy(), jakartaTime(payment.getRecordedAt()))).toList();
        return new InvoiceDetailResponseDTO(invoice.getInvoiceNumber(), claim.id(), invoice.getInvoiceDate(),
                invoice.getDueDate(), invoice.getTotalAmount(), paidAmount,
                Math.subtractExact(invoice.getTotalAmount(), paidAmount), invoice.getStatus(paidAmount),
                jakartaTime(invoice.getCreatedAt()), jakartaTime(invoice.getCancelledAt()), invoice.getCancelledBy(),
                invoice.getCancellationReason(), claim.claimDate(), claim.items(), paymentHistory);
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(clock.withZone(TimeConfig.ZONE)).truncatedTo(ChronoUnit.MICROS);
    }

    private static OffsetDateTime jakartaTime(OffsetDateTime value) {
        return value == null ? null : value.atZoneSameInstant(TimeConfig.ZONE).toOffsetDateTime();
    }
}
