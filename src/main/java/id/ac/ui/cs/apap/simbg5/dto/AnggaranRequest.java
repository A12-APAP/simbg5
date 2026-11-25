package id.ac.ui.cs.apap.simbg5.dto;

import id.ac.ui.cs.apap.simbg5.model.AnggaranStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

public record AnggaranRequest(
        @NotBlank @Size(max = 64) String sekolahId,
        @NotNull LocalDate startPeriod,
        @NotNull LocalDate endPeriod,
        @NotNull @Positive BigDecimal totalAnggaran,
        @NotNull AnggaranStatus status,
        @Size(max = 255) String description) {
}
