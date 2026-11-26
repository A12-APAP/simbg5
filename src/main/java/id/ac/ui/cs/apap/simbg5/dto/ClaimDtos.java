package id.ac.ui.cs.apap.simbg5.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import id.ac.ui.cs.apap.simbg5.model.ClaimStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

public final class ClaimDtos {

    private ClaimDtos() {
    }

    public record AddClaimRequestDTO(
            @NotBlank @Size(max = 24) String anggaranId,
            @NotNull LocalDate claimDate,
            @Size(max = 255) String description) {

        @JsonAnySetter
        void rejectUnknownField(String name, Object value) {
            throw new IllegalArgumentException("Field klaim tidak didukung");
        }
    }

    public record UpdateClaimRequestDTO(@NotNull LocalDate claimDate, @Size(max = 255) String description) {

        @JsonAnySetter
        void rejectUnknownField(String name, Object value) {
            throw new IllegalArgumentException("Field klaim tidak didukung");
        }
    }

    public record AddClaimItemRequestDTO(
            @NotBlank @Size(max = 24) String budgetComponentId,
            @NotBlank @Size(max = 255) String description,
            @NotNull @Positive BigDecimal quantity,
            @NotNull @Positive BigDecimal unitPrice) {

        @JsonAnySetter
        void rejectUnknownField(String name, Object value) {
            throw new IllegalArgumentException("Field klaim tidak didukung");
        }
    }

    public record ChangeClaimStatusRequestDTO(@NotNull ClaimStatus status, @Size(max = 255) String rejectedReason) {
    }

    public record ClaimResponseDTO(String id, String anggaranId, LocalDate claimDate, long totalClaim,
            ClaimStatus status) {
    }

    public record ClaimItemResponseDTO(String id, String budgetComponentId, String description, int quantity,
                       long unitPrice, long amount) {
    }

    public record ClaimStatusLogResponseDTO(ClaimStatus status, String actorId, String reason,
            OffsetDateTime occurredAt) {
    }

    public record ClaimDetailResponseDTO(
            String id, String anggaranId, LocalDate claimDate, long totalClaim, ClaimStatus status,
            String description, String submittedBy, OffsetDateTime submittedAt, String approvedBy,
            OffsetDateTime approvedAt, String rejectedReason, int rejectionCount, OffsetDateTime createdAt,
            OffsetDateTime updatedAt, List<ClaimItemResponseDTO> items, List<ClaimStatusLogResponseDTO> statusHistory) {
    }
}
