package id.ac.ui.cs.apap.simbg5.repository;

import id.ac.ui.cs.apap.simbg5.model.ClaimStatusLog;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ClaimStatusLogRepository extends JpaRepository<ClaimStatusLog, Long> {

    List<ClaimStatusLog> findByClaimIdOrderById(String claimId);
}
