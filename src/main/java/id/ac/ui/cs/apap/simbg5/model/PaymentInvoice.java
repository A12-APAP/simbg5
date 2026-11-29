package id.ac.ui.cs.apap.simbg5.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import lombok.Getter;

@Entity
@Getter
public class PaymentInvoice {

    @Id
    @Column(length = 17)
    private String invoiceNumber;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "claim_id", nullable = false, updatable = false, unique = true)
    private Claim claim;

    private LocalDate invoiceDate;
    private LocalDate dueDate;
    private long totalAmount;
    private OffsetDateTime createdAt;
    private OffsetDateTime cancelledAt;
    private String cancelledBy;
    private String cancellationReason;

    protected PaymentInvoice() {
    }

    public PaymentInvoice(String invoiceNumber, Claim claim, LocalDate invoiceDate, LocalDate dueDate,
                          OffsetDateTime createdAt) {
        this.invoiceNumber = invoiceNumber;
        this.claim = claim;
        this.invoiceDate = invoiceDate;
        this.dueDate = dueDate;
        this.totalAmount = claim.getTotalAmount();
        this.createdAt = createdAt;
    }

    public void cancel(String actorId, String reason, OffsetDateTime now) {
        cancelledAt = now;
        cancelledBy = actorId;
        cancellationReason = reason;
    }

    public InvoiceStatus getStatus(long paidAmount) {
        if (cancelledAt != null) {
            return InvoiceStatus.DIBATALKAN;
        }
        if (paidAmount == 0) {
            return InvoiceStatus.BELUM_DIBAYAR;
        }
        return paidAmount == totalAmount ? InvoiceStatus.LUNAS : InvoiceStatus.DIBAYAR_SEBAGIAN;
    }
}
