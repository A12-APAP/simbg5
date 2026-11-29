package id.ac.ui.cs.apap.simbg5.repository;

import id.ac.ui.cs.apap.simbg5.model.Budget;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BudgetRepository extends JpaRepository<Budget, String> {

    List<Budget> findAllBySchoolIdIn(Set<String> schoolIds, Sort sort);

    @Query("""
            select b from Budget b
            where (:schoolId is null or b.schoolId = :schoolId)
                and b.endPeriod >= coalesce(:from, b.startPeriod)
                and b.startPeriod <= coalesce(:to, b.endPeriod)
            """)
    List<Budget> findForInternalReport(@Param("schoolId") String schoolId,
            @Param("from") LocalDate from, @Param("to") LocalDate to, Sort sort);

    @Query("select b.schoolId from Budget b where b.id = :id")
    Optional<String> findSchoolId(@Param("id") String id);

    // All component writers must lock the parent before reading or changing allocation state.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Budget a where a.id = :id")
    Optional<Budget> findByIdForUpdate(@Param("id") String id);
}
