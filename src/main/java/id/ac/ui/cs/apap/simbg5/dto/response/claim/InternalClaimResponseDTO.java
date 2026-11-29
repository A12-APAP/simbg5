package id.ac.ui.cs.apap.simbg5.dto.response.claim;

import id.ac.ui.cs.apap.simbg5.model.ClaimStatus;
import java.time.LocalDate;
import java.time.OffsetDateTime;

public record InternalClaimResponseDTO(String id, String anggaranId, LocalDate claimDate, ClaimStatus status,
                                       long totalClaim, OffsetDateTime approvedAt) {
}
