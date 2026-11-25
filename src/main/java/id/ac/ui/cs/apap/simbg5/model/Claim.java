package id.ac.ui.cs.apap.simbg5.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import lombok.Getter;

@Entity
@Getter
public class Claim {

    @Id
    private String id;

    @Column(nullable = false, updatable = false)
    private String anggaranId;

    @Column(nullable = false)
    private LocalDate claimDate;

    @Column(nullable = false)
    private long totalClaim;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ClaimStatus status;

    @Column(nullable = false, updatable = false)
    private String submittedBy;

    private OffsetDateTime submittedAt;

    private String approvedBy;
    private OffsetDateTime approvedAt;
    private String rejectedReason;
    private int rejectionCount;
    private String description;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;

    protected Claim() {
    }

    public Claim(String id, String anggaranId, LocalDate claimDate, String description,
                 String submittedBy, OffsetDateTime now) {
        this.id = id;
        this.anggaranId = anggaranId;
        this.claimDate = claimDate;
        this.description = description;
        this.status = ClaimStatus.DRAFT;
        this.submittedBy = submittedBy;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void edit(LocalDate date, String notes, OffsetDateTime now) {
        claimDate = date;
        description = notes;
        updatedAt = now;
    }

    public void recalculate(long total, OffsetDateTime now) {
        totalClaim = total;
        updatedAt = now;
    }

    public void submit(OffsetDateTime now) {
        submittedAt = now;
        changeStatus(ClaimStatus.DIAJUKAN, now);
    }

    public void verify(OffsetDateTime now) {
        changeStatus(ClaimStatus.DIVERIFIKASI, now);
    }

    public void approve(String actor, OffsetDateTime now) {
        approvedBy = actor;
        approvedAt = now;
        changeStatus(ClaimStatus.DISETUJUI, now);
    }

    public void reject(String reason, OffsetDateTime now) {
        rejectedReason = reason;
        rejectionCount++;
        changeStatus(ClaimStatus.DITOLAK, now);
    }

    public void reopen(OffsetDateTime now) {
        rejectedReason = null;
        changeStatus(ClaimStatus.DRAFT, now);
    }

    public void cancel(OffsetDateTime now) {
        changeStatus(ClaimStatus.DIBATALKAN, now);
    }

    private void changeStatus(ClaimStatus next, OffsetDateTime now) {
        status = next;
        updatedAt = now;
    }
}
