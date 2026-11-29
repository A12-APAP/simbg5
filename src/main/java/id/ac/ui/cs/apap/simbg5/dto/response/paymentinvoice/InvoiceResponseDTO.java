package id.ac.ui.cs.apap.simbg5.dto.response.paymentinvoice;

import id.ac.ui.cs.apap.simbg5.model.InvoiceStatus;
import java.time.LocalDate;

public record InvoiceResponseDTO(String invoiceNumber, String claimId, LocalDate invoiceDate, LocalDate dueDate,
        long totalAmount, long paidAmount, long remainingAmount, InvoiceStatus status) {
}
