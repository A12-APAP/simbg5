package id.ac.ui.cs.apap.simbg5.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import lombok.Getter;

@Entity
@Table(name = "denda_insiden")
@Getter
public class DendaInsiden {

    @Id
    @Column(length = 24)
    private String id;

    @Column(name = "laporan_insiden_id", nullable = false, length = 64, unique = true)
    private String laporanInsidenId;

    @Column(name = "sekolah_id", nullable = false, length = 64)
    private String sekolahId;

    @Column(name = "jenis_denda", nullable = false, length = 127)
    private String jenisDenda;

    @Column(nullable = false, precision = 19, scale = 0)
    private BigDecimal nominal;

    @Column(nullable = false, length = 64)
    private String status;

    @Column(nullable = false, columnDefinition = "text")
    private String alasan;

    @Column(name = "ditetapkan_at", nullable = false)
    private OffsetDateTime ditetapkanAt;

    @Column(name = "ditetapkan_by", nullable = false, length = 64)
    private String ditetapkanBy;

    @Column(name = "cancelled_at")
    private OffsetDateTime cancelledAt;

    @Column(name = "cancelled_by", length = 64)
    private String cancelledBy;

    @Column(name = "cancellation_reason", columnDefinition = "text")
    private String cancellationReason;

    public void update(String jenisDenda, BigDecimal nominal, String alasan) {
        this.jenisDenda = jenisDenda;
        this.nominal = nominal;
        this.alasan = alasan;
    }

    public void cancel(String actor, OffsetDateTime time, String reason) {
        status = "DIBATALKAN";
        cancelledBy = actor;
        cancelledAt = time;
        cancellationReason = reason;
    }

    protected DendaInsiden() {
    }

    public DendaInsiden(String id, String laporanInsidenId, String sekolahId, String jenisDenda,
            BigDecimal nominal, String status, String alasan, OffsetDateTime ditetapkanAt, String ditetapkanBy) {
        this.id = id;
        this.laporanInsidenId = laporanInsidenId;
        this.sekolahId = sekolahId;
        this.jenisDenda = jenisDenda;
        this.nominal = nominal;
        this.status = status;
        this.alasan = alasan;
        this.ditetapkanAt = ditetapkanAt;
        this.ditetapkanBy = ditetapkanBy;
    }
}
