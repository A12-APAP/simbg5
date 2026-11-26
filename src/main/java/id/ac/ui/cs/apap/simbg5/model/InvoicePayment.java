package id.ac.ui.cs.apap.simbg5.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import lombok.Getter;

@Entity
@Getter
public class InvoicePayment {

    @Id
    @Column(length = 24)
    private String id;

    private String invoiceNumber;
    private long amount;
    private LocalDate paymentDate;
    private String transactionReference;
    private String recordedBy;
    private OffsetDateTime recordedAt;

    protected InvoicePayment() {
    }

    public InvoicePayment(String id, String invoiceNumber, long amount, LocalDate paymentDate,
                          String transactionReference, String recordedBy, OffsetDateTime recordedAt) {
        this.id = id;
        this.invoiceNumber = invoiceNumber;
        this.amount = amount;
        this.paymentDate = paymentDate;
        this.transactionReference = transactionReference;
        this.recordedBy = recordedBy;
        this.recordedAt = recordedAt;
    }
}
