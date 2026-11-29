package id.ac.ui.cs.apap.simbg5.repository.ledger;

import java.time.LocalDate;
import java.time.OffsetDateTime;

public record InvoicePayment(String id, String invoiceNumber, long amount, LocalDate paymentDate,
                             String transactionReference, String recordedBy, OffsetDateTime recordedAt) {
}
