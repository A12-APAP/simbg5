package id.ac.ui.cs.apap.simbg5.dto.response.claim;

import id.ac.ui.cs.apap.simbg5.model.ClaimStatus;
import java.time.OffsetDateTime;

public record ClaimStatusLogResponseDTO(ClaimStatus status, String actorId, String reason,
        OffsetDateTime occurredAt) {
}
