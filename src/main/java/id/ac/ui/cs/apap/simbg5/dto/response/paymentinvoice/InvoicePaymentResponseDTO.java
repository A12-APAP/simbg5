package id.ac.ui.cs.apap.simbg5.dto.response.paymentinvoice;

import java.time.LocalDate;
import java.time.OffsetDateTime;

public record InvoicePaymentResponseDTO(String id, long amount, LocalDate paymentDate,
        String transactionReference, String recordedBy, OffsetDateTime recordedAt) {
}
