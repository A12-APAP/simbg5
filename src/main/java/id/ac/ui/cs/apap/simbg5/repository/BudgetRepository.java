package id.ac.ui.cs.apap.simbg5.repository;

import id.ac.ui.cs.apap.simbg5.model.Budget;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BudgetRepository extends JpaRepository<Budget, String> {

    // All component writers must lock the parent before reading or changing allocation state.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Budget a where a.id = :id")
    Optional<Budget> findByIdForUpdate(@Param("id") String id);
}
