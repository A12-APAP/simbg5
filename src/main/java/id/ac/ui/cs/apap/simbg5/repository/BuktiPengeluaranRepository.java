package id.ac.ui.cs.apap.simbg5.repository;

import id.ac.ui.cs.apap.simbg5.model.BuktiPengeluaran;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BuktiPengeluaranRepository extends JpaRepository<BuktiPengeluaran, String> {

    @Query("""
            select b.id as id, b.claimItemId as claimItemId, b.namaFile as namaFile, b.fileUrl as fileUrl,
                   b.tipeFile as tipeFile, b.uploadedBy as uploadedBy, b.createdAt as createdAt
            from BuktiPengeluaran b where b.claimItemId = :itemId order by b.createdAt, b.id
            """)
    List<Metadata> findMetadata(@Param("itemId") String itemId);

    Optional<BuktiPengeluaran> findByIdAndClaimItemId(String id, String claimItemId);

    interface Metadata {

        String getId();

        String getClaimItemId();

        String getNamaFile();

        String getFileUrl();

        String getTipeFile();

        String getUploadedBy();

        OffsetDateTime getCreatedAt();
    }
}
