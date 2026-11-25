package id.ac.ui.cs.apap.simbg5.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import java.time.OffsetDateTime;
import lombok.Getter;

@Entity
@Getter
public class BudgetComponent {

    @Id
    @Column(length = 24)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "anggaran_id", nullable = false, updatable = false)
    private Anggaran budget;

    @Column(nullable = false, length = 64)
    private String materialId;

    @Column(nullable = false)
    private String componentName;

    @Column(nullable = false)
    private long allocatedAmount;

    @Column(nullable = false)
    private long maxRate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private RateBasis rateBasis;

    private String description;

    @Column(nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(nullable = false)
    private OffsetDateTime updatedAt;

    protected BudgetComponent() {
    }

    public BudgetComponent(String id, Anggaran budget, OffsetDateTime now) {
        this.id = id;
        this.budget = budget;
        this.createdAt = now;
    }

    public void update(String materialId, String componentName, long allocatedAmount, long maxRate,
                       RateBasis rateBasis, String description, OffsetDateTime now) {
        this.materialId = materialId;
        this.componentName = componentName;
        this.allocatedAmount = allocatedAmount;
        this.maxRate = maxRate;
        this.rateBasis = rateBasis;
        this.description = description;
        this.updatedAt = now;
    }
}
