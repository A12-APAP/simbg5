package id.ac.ui.cs.apap.simbg5.repository;

import id.ac.ui.cs.apap.simbg5.model.Anggaran;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AnggaranRepository extends JpaRepository<Anggaran, String> {

    // All component writers must lock the parent before reading or changing allocation state.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Anggaran a where a.id = :id")
    Optional<Anggaran> findByIdForUpdate(@Param("id") String id);
}
