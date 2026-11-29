package id.ac.ui.cs.apap.simbg5.dto.request.claim;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record UpdateClaimRequestDTO(@NotNull LocalDate claimDate, @Size(max = 255) String description) {

    @JsonAnySetter
    void rejectUnknownField(String name, Object value) {
        throw new IllegalArgumentException("Field klaim tidak didukung");
    }
}
