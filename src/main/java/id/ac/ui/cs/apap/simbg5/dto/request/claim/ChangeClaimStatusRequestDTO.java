package id.ac.ui.cs.apap.simbg5.dto.request.claim;

import id.ac.ui.cs.apap.simbg5.model.ClaimStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ChangeClaimStatusRequestDTO(@NotNull ClaimStatus status, @Size(max = 255) String rejectedReason) {
}
