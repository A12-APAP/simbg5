package id.ac.ui.cs.apap.simbg5.repository;

import id.ac.ui.cs.apap.simbg5.model.Claim;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ClaimRepository extends JpaRepository<Claim, String> {

    List<Claim> findAllByOrderByCreatedAtDescIdDesc();

    @Query("""
            select c from Claim c
            where c.submittedBy = :submittedBy
                and c.budgetId in (select b.id from Budget b where b.schoolId in :schoolIds)
            order by c.createdAt desc, c.id desc
            """)
    List<Claim> findScopedClaims(@Param("submittedBy") String submittedBy, @Param("schoolIds") Set<String> schoolIds);

    @Query("select c.budgetId from Claim c where c.id = :id")
    Optional<String> findBudgetId(@Param("id") String id);

    @Query("select c.budgetId from Claim c where c.id = :id and c.submittedBy = :submittedBy")
    Optional<String> findBudgetIdBySubmitter(@Param("id") String id, @Param("submittedBy") String submittedBy);
}
