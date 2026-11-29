package id.ac.ui.cs.apap.simbg5.dto.request.claim;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record AddClaimRequestDTO(
        @NotBlank @Size(max = 24) String anggaranId,
        @NotNull LocalDate claimDate,
        @Size(max = 255) String description) {

    @JsonAnySetter
    void rejectUnknownField(String name, Object value) {
        throw new IllegalArgumentException("Field klaim tidak didukung");
    }
}
