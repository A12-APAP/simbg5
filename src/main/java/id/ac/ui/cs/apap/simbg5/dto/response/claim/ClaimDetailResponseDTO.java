package id.ac.ui.cs.apap.simbg5.dto.response.claim;

import id.ac.ui.cs.apap.simbg5.dto.response.claimitem.ClaimItemResponseDTO;
import id.ac.ui.cs.apap.simbg5.model.ClaimStatus;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

public record ClaimDetailResponseDTO(
        String id, String anggaranId, LocalDate claimDate, long totalClaim, ClaimStatus status,
        String description, String submittedBy, OffsetDateTime submittedAt, String approvedBy,
        OffsetDateTime approvedAt, String rejectedReason, int rejectionCount, OffsetDateTime createdAt,
        OffsetDateTime updatedAt, List<ClaimItemResponseDTO> items, List<ClaimStatusLogResponseDTO> statusHistory) {
}
