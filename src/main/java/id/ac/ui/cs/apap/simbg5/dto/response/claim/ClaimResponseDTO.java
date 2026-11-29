package id.ac.ui.cs.apap.simbg5.dto.response.claim;

import id.ac.ui.cs.apap.simbg5.model.ClaimStatus;
import java.time.LocalDate;

public record ClaimResponseDTO(String id, String anggaranId, LocalDate claimDate, long totalClaim,
        ClaimStatus status) {
}
