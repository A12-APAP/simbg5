package id.ac.ui.cs.apap.simbg5.model;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.time.OffsetDateTime;
import lombok.Getter;

@Entity
@Getter
public class ClaimStatusLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String claimId;

    @Enumerated(EnumType.STRING)
    private ClaimStatus status;

    private String actorId;
    private String reason;
    private OffsetDateTime occurredAt;

    protected ClaimStatusLog() {
    }

    public ClaimStatusLog(String claimId, ClaimStatus status, String actorId, String reason,
                          OffsetDateTime occurredAt) {
        this.claimId = claimId;
        this.status = status;
        this.actorId = actorId;
        this.reason = reason;
        this.occurredAt = occurredAt;
    }
}
