package id.ac.ui.cs.apap.simbg5.dto.response.budget;

import id.ac.ui.cs.apap.simbg5.model.BudgetStatus;
import java.time.LocalDate;
import java.time.OffsetDateTime;

public record BudgetResponseDTO(
        String id, String sekolahId, String namaSekolah, LocalDate startPeriod, LocalDate endPeriod,
        long totalAnggaran, BudgetStatus status, String description, OffsetDateTime createdAt,
        OffsetDateTime updatedAt, long totalAllocated, long remainingAmount) {
}
