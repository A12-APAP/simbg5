package id.ac.ui.cs.apap.simbg5.dto.response.paymentinvoice;

import id.ac.ui.cs.apap.simbg5.dto.response.claimitem.ClaimItemResponseDTO;
import id.ac.ui.cs.apap.simbg5.model.InvoiceStatus;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

public record InvoiceDetailResponseDTO(String invoiceNumber, String claimId, LocalDate invoiceDate,
        LocalDate dueDate, long totalAmount, long paidAmount, long remainingAmount, InvoiceStatus status,
        OffsetDateTime createdAt, OffsetDateTime cancelledAt, String cancelledBy, String cancellationReason,
        LocalDate claimDate, List<ClaimItemResponseDTO> claimItems, List<InvoicePaymentResponseDTO> payments) {
}
