package id.ac.ui.cs.apap.simbg5.repository;

import id.ac.ui.cs.apap.simbg5.model.ClaimItem;
import id.ac.ui.cs.apap.simbg5.model.ClaimStatus;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ClaimItemRepository extends JpaRepository<ClaimItem, String> {

    List<ClaimItem> findByClaimIdOrderById(String claimId);

    Optional<ClaimItem> findByIdAndClaimId(String id, String claimId);

    boolean existsByIdAndClaimId(String id, String claimId);

    @Query("""
            select coalesce(sum(case when c.status in :reserving then i.amount else 0L end), 0L) as amount,
                coalesce(max(i.unitPrice), 0L) as maxUnitPrice
            from ClaimItem i join Claim c on c.id = i.claimId
            where i.budgetComponentId = :componentId and i.id <> :excludedId and i.claimId <> :excludedClaimId
            """)
    Usage usage(@Param("componentId") String componentId, @Param("excludedId") String excludedId,
                @Param("excludedClaimId") String excludedClaimId, @Param("reserving") Set<ClaimStatus> reserving);

    interface Usage {

        long getAmount();

        long getMaxUnitPrice();
    }
}
