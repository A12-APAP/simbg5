package id.ac.ui.cs.apap.simbg5.dto;

import id.ac.ui.cs.apap.simbg5.model.AnggaranStatus;
import java.time.LocalDate;
import java.time.OffsetDateTime;

public record AnggaranResponse(
        String id, String sekolahId, String namaSekolah, LocalDate startPeriod, LocalDate endPeriod,
        long totalAnggaran, AnggaranStatus status, String description, OffsetDateTime createdAt,
        OffsetDateTime updatedAt, long totalAllocated, long remainingAmount) {
}
