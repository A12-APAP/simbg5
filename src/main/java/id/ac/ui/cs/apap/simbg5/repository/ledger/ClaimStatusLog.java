package id.ac.ui.cs.apap.simbg5.repository.ledger;

import id.ac.ui.cs.apap.simbg5.model.ClaimStatus;
import java.time.OffsetDateTime;

public record ClaimStatusLog(String claimId, ClaimStatus status, String actorId, String reason,
                             OffsetDateTime occurredAt) {
}
