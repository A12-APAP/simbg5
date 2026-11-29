package id.ac.ui.cs.apap.simbg5.repository.ledger;

import id.ac.ui.cs.apap.simbg5.model.ClaimStatus;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class ClaimStatusLogRepository {

    private final JdbcTemplate jdbc;

    public ClaimStatusLogRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void save(ClaimStatusLog log) {
        jdbc.update("""
                insert into claim_status_log (claim_id, status, actor_id, reason, occurred_at)
                values (?, ?, ?, ?, ?)
                """, log.claimId(), log.status().name(), log.actorId(), log.reason(), log.occurredAt());
    }

    public List<ClaimStatusLog> findByClaimIdOrderById(String claimId) {
        return jdbc.query("""
                select claim_id, status, actor_id, reason, occurred_at
                from claim_status_log where claim_id = ? order by id
                """, (row, index) -> new ClaimStatusLog(row.getString("claim_id"),
                ClaimStatus.valueOf(row.getString("status")), row.getString("actor_id"), row.getString("reason"),
                row.getObject("occurred_at", OffsetDateTime.class)), claimId);
    }
}
