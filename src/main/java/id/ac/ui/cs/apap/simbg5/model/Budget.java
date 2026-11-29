package id.ac.ui.cs.apap.simbg5.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import lombok.Getter;

@Entity
@Table(name = "anggaran")
@Getter
public class Budget {

    @Id
    @Column(length = 24)
    private String id;

    @Column(name = "sekolah_id", nullable = false, length = 64)
    private String schoolId;

    @Column(nullable = false)
    private LocalDate startPeriod;

    @Column(nullable = false)
    private LocalDate endPeriod;

    @Column(name = "total_anggaran", nullable = false)
    private long totalBudget;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private BudgetStatus status;

    private String description;

    @Column(nullable = false)
    private OffsetDateTime createdAt;

    @Column(nullable = false)
    private OffsetDateTime updatedAt;

    protected Budget() {
    }

    public Budget(String id, String schoolId, LocalDate startPeriod, LocalDate endPeriod, long totalBudget,
                    BudgetStatus status, String description, OffsetDateTime now) {
        this.id = id;
        this.schoolId = schoolId;
        this.startPeriod = startPeriod;
        this.endPeriod = endPeriod;
        this.totalBudget = totalBudget;
        this.status = status;
        this.description = description;
        this.createdAt = now;
        this.updatedAt = now;
    }
}
