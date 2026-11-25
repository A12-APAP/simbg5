package id.ac.ui.cs.apap.simbg5.repository;

import id.ac.ui.cs.apap.simbg5.model.Claim;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ClaimRepository extends JpaRepository<Claim, String> {

    List<Claim> findAllByOrderByCreatedAtDescIdDesc();

    List<Claim> findBySubmittedByOrderByCreatedAtDescIdDesc(String submittedBy);

    @Query("select c.anggaranId from Claim c where c.id = :id")
    Optional<String> findBudgetId(@Param("id") String id);
}
