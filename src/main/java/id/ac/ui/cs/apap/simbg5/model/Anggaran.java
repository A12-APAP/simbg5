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
public class Anggaran {

    @Id
    @Column(length = 24)
    private String id;

    @Column(nullable = false, length = 64)
    private String sekolahId;

    @Column(nullable = false)
    private LocalDate startPeriod;

    @Column(nullable = false)
    private LocalDate endPeriod;

    @Column(nullable = false)
    private long totalAnggaran;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private AnggaranStatus status;

    private String description;

    @Column(nullable = false)
    private OffsetDateTime createdAt;

    @Column(nullable = false)
    private OffsetDateTime updatedAt;

    protected Anggaran() {
    }

    public Anggaran(String id, String sekolahId, LocalDate startPeriod, LocalDate endPeriod, long totalAnggaran,
                    AnggaranStatus status, String description, OffsetDateTime now) {
        this.id = id;
        this.sekolahId = sekolahId;
        this.startPeriod = startPeriod;
        this.endPeriod = endPeriod;
        this.totalAnggaran = totalAnggaran;
        this.status = status;
        this.description = description;
        this.createdAt = now;
        this.updatedAt = now;
    }
}
