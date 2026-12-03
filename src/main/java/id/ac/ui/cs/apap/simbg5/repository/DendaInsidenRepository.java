package id.ac.ui.cs.apap.simbg5.repository;

import id.ac.ui.cs.apap.simbg5.model.DendaInsiden;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DendaInsidenRepository extends JpaRepository<DendaInsiden, String> {

    List<DendaInsiden> findAllBySekolahIdIn(Set<String> sekolahIds, Sort sort);

    Optional<DendaInsiden> findByLaporanInsidenId(String laporanInsidenId);

    @Query(value = "select nextval('denda_insiden_id_seq')", nativeQuery = true)
    long nextNumber();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<DendaInsiden> findLockedById(String id);
}
