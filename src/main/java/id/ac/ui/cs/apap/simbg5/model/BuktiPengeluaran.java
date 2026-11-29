package id.ac.ui.cs.apap.simbg5.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import java.time.OffsetDateTime;
import lombok.Getter;

@Entity
@Getter
public class BuktiPengeluaran {

    @Id
    @Column(length = 24)
    private String id;

    @Column(nullable = false, length = 24)
    private String claimItemId;

    @Column(nullable = false)
    private String namaFile;

    @Column(nullable = false)
    private String fileUrl;

    @Column(nullable = false, length = 127)
    private String tipeFile;

    @Column(nullable = false, length = 64)
    private String uploadedBy;

    @Column(nullable = false)
    private OffsetDateTime createdAt;

    @Column(nullable = false, columnDefinition = "bytea")
    private byte[] content;

    protected BuktiPengeluaran() {
    }

    public BuktiPengeluaran(String id, String claimItemId, String namaFile, String fileUrl, String tipeFile,
                            String uploadedBy, OffsetDateTime createdAt, byte[] content) {
        this.id = id;
        this.claimItemId = claimItemId;
        this.namaFile = namaFile;
        this.fileUrl = fileUrl;
        this.tipeFile = tipeFile;
        this.uploadedBy = uploadedBy;
        this.createdAt = createdAt;
        this.content = content;
    }
}
