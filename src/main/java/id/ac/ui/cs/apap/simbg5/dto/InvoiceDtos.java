package id.ac.ui.cs.apap.simbg5.dto;

import id.ac.ui.cs.apap.simbg5.dto.ClaimDtos.ClaimItemResponseDTO;
import id.ac.ui.cs.apap.simbg5.model.ClaimStatus;
import id.ac.ui.cs.apap.simbg5.model.InvoiceStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

public final class InvoiceDtos {

    private InvoiceDtos() {
    }

    public record CreateInvoiceRequestDTO(@NotBlank @Size(max = 24) String claimId,
            @NotNull LocalDate invoiceDate, @NotNull LocalDate dueDate) {
    }

    public record RecordPaymentRequestDTO(@NotNull @Positive BigDecimal amount, @NotNull LocalDate paymentDate,
            @NotBlank @Size(max = 120) String transactionReference) {
    }

    public record CancelInvoiceRequestDTO(@NotBlank @Size(max = 255) String reason) {
    }

    public record InvoiceResponseDTO(String invoiceNumber, String claimId, LocalDate invoiceDate, LocalDate dueDate,
            long totalAmount, long paidAmount, long remainingAmount, InvoiceStatus status) {
    }

    public record InvoiceDetailResponseDTO(String invoiceNumber, String claimId, LocalDate invoiceDate,
            LocalDate dueDate, long totalAmount, long paidAmount, long remainingAmount, InvoiceStatus status,
            OffsetDateTime createdAt, OffsetDateTime cancelledAt, String cancelledBy, String cancellationReason,
            LocalDate claimDate, List<ClaimItemResponseDTO> claimItems, List<InvoicePaymentResponseDTO> payments) {
    }

    public record InvoicePaymentResponseDTO(String id, long amount, LocalDate paymentDate,
            String transactionReference, String recordedBy, OffsetDateTime recordedAt) {
    }

    public record ClaimStatusStatisticDTO(ClaimStatus status, long claimCount, BigInteger totalAmount) {
    }

    public record InvoicePeriodStatisticDTO(String status, long invoiceCount, BigInteger totalAmount) {
    }

    public record InvoiceStatisticResponseDTO(List<ClaimStatusStatisticDTO> claimsByStatus,
            List<InvoicePeriodStatisticDTO> invoiceStatistics) {
    }
}
