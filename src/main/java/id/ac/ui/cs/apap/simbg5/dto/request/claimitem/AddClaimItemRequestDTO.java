package id.ac.ui.cs.apap.simbg5.dto.request.claimitem;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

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
