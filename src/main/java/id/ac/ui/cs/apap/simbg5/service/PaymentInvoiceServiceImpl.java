package id.ac.ui.cs.apap.simbg5.service;

import id.ac.ui.cs.apap.simbg5.config.TimeConfig;
import id.ac.ui.cs.apap.simbg5.dto.request.paymentinvoice.CancelInvoiceRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.paymentinvoice.ClaimStatusStatisticDTO;
import id.ac.ui.cs.apap.simbg5.dto.request.paymentinvoice.CreateInvoiceRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.paymentinvoice.InvoiceDetailResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.paymentinvoice.InvoiceDashboardTotals;
import id.ac.ui.cs.apap.simbg5.dto.response.paymentinvoice.InvoicePaymentResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.paymentinvoice.InvoicePeriodStatisticDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.paymentinvoice.InvoiceResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.paymentinvoice.InvoiceStatisticResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.request.paymentinvoice.RecordPaymentRequestDTO;
import id.ac.ui.cs.apap.simbg5.exception.BadRequestException;
import id.ac.ui.cs.apap.simbg5.exception.ConflictException;
import id.ac.ui.cs.apap.simbg5.exception.NotFoundException;
import id.ac.ui.cs.apap.simbg5.model.Claim;
import id.ac.ui.cs.apap.simbg5.model.ClaimStatus;
import id.ac.ui.cs.apap.simbg5.repository.ledger.InvoicePayment;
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
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PaymentInvoiceServiceImpl implements PaymentInvoiceService {

    private final PaymentInvoiceRepository invoiceRepository;
    private final InvoicePaymentRepository paymentRepository;
    private final ClaimRepository claimRepository;
    private final BudgetService budgets;
    private final InvoiceNumberRepository invoiceNumbers;
    private final SequenceIdGenerator ids;
    private final ClaimService claimService;
    private final Clock clock;

    public PaymentInvoiceServiceImpl(PaymentInvoiceRepository invoiceRepository,
                                     InvoicePaymentRepository paymentRepository, ClaimRepository claimRepository,
                                     BudgetService budgets, InvoiceNumberRepository invoiceNumbers,
                                     SequenceIdGenerator ids,
                                     ClaimService claimService, Clock clock) {
        this.invoiceRepository = invoiceRepository;
        this.paymentRepository = paymentRepository;
        this.claimRepository = claimRepository;
        this.budgets = budgets;
        this.invoiceNumbers = invoiceNumbers;
        this.ids = ids;
        this.claimService = claimService;
        this.clock = clock;
    }

    @Override
    public InvoiceDashboardTotals getDashboardTotals(CurrentUser user) {
        var invoices = user.hasRole(Role.KEPALA_SPPG)
                ? invoiceRepository.findByClaim_SubmittedByOrderByCreatedAtDescInvoiceNumberDesc(user.id())
                : invoiceRepository.findAll();
        BigInteger total = BigInteger.ZERO;
        for (PaymentInvoice invoice : invoices) {
            total = total.add(BigInteger.valueOf(invoice.getTotalAmount()));
        }
        return new InvoiceDashboardTotals(invoices.size(), total);
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public List<InvoiceResponseDTO> getAllInvoices(CurrentUser user) {
        List<PaymentInvoice> invoices;
        if (user.hasRole(Role.KEPALA_SPPG)) {
            invoices = invoiceRepository.findByClaim_SubmittedByOrderByCreatedAtDescInvoiceNumberDesc(user.id());
        } else {
            invoices = invoiceRepository.findAllByOrderByCreatedAtDescInvoiceNumberDesc();
        }
        if (invoices.isEmpty()) {
            return List.of();
        }
        List<String> invoiceNumbers = invoices.stream().map(PaymentInvoice::getInvoiceNumber).toList();
        Map<String, Long> paidByNumber = paymentRepository.getPaymentTotals(invoiceNumbers).stream()
                .collect(Collectors.toMap(
                InvoicePaymentRepository.PaymentTotal::invoiceNumber,
                InvoicePaymentRepository.PaymentTotal::paidAmount));
        List<InvoiceResponseDTO> response = new ArrayList<>();
        for (PaymentInvoice invoice : invoices) {
            long paidAmount = paidByNumber.getOrDefault(invoice.getInvoiceNumber(), 0L);
            long remainingAmount = Math.subtractExact(invoice.getTotalAmount(), paidAmount);
            response.add(new InvoiceResponseDTO(invoice.getInvoiceNumber(), invoice.getClaim().getId(),
                    invoice.getInvoiceDate(), invoice.getDueDate(), invoice.getTotalAmount(), paidAmount,
                    remainingAmount, invoice.getStatus(paidAmount)));
        }
        return List.copyOf(response);
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public InvoiceDetailResponseDTO getInvoiceByNumber(CurrentUser user, String invoiceNumber) {
        PaymentInvoice invoice = invoiceRepository.findById(invoiceNumber)
                .filter(row -> !user.hasRole(Role.KEPALA_SPPG) || user.id().equals(row.getClaim().getSubmittedBy()))
                .orElseThrow(PaymentInvoiceServiceImpl::invoiceNotFound);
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
        budgets.lockBudget(budgetId);
        Claim claim = claimRepository.findById(claimId)
                .orElseThrow(() -> new NotFoundException("Klaim tidak ditemukan"));
        if (claim.getStatus() != ClaimStatus.DISETUJUI || claim.getTotalAmount() <= 0) {
            throw new ConflictException("Invoice hanya dapat dibuat untuk klaim yang disetujui dan bernilai positif");
        }
        if (invoiceRepository.existsByClaim_Id(claimId)) {
            throw new ConflictException("Klaim ini sudah memiliki invoice");
        }
        claimService.validateReservation(claim);

        PaymentInvoice invoice = new PaymentInvoice(invoiceNumbers.nextInvoiceNumber(year), claim,
                request.invoiceDate(), request.dueDate(), now());
        PaymentInvoice savedInvoice = invoiceRepository.saveAndFlush(invoice);
        return toResponse(user, savedInvoice, List.of());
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
        paymentRepository.save(new InvoicePayment(id, invoiceNumber, amount, request.paymentDate(),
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
        return invoiceRepository.findByNumberForUpdate(invoiceNumber)
                .orElseThrow(PaymentInvoiceServiceImpl::invoiceNotFound);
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
        return payments.stream().mapToLong(InvoicePayment::amount).reduce(0L, Math::addExact);
    }

    private InvoiceDetailResponseDTO toResponse(CurrentUser user, PaymentInvoice invoice,
                                                List<InvoicePayment> payments) {
        var claim = claimService.getClaimForInvoice(user, invoice.getClaim().getId());
        long paidAmount = getPaidAmount(payments);
        var paymentHistory = payments.stream().map(payment -> new InvoicePaymentResponseDTO(payment.id(),
                payment.amount(), payment.paymentDate(), payment.transactionReference(),
                payment.recordedBy(), jakartaTime(payment.recordedAt()))).toList();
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
