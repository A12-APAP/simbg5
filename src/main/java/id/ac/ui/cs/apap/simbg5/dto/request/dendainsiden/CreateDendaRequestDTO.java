package id.ac.ui.cs.apap.simbg5.dto.request.dendainsiden;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Digits;
import java.math.BigDecimal;

public record CreateDendaRequestDTO(
        @NotBlank @Size(max = 64) String laporanInsidenId,
        @NotBlank @Size(max = 127) String jenisDenda,
        @NotNull @Positive @Digits(integer = 19, fraction = 0) BigDecimal nominal,
        @NotBlank String alasan) {
}
