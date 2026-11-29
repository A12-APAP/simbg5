package id.ac.ui.cs.apap.simbg5.dto.request.budgetcomponent;

import id.ac.ui.cs.apap.simbg5.model.RateBasis;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record AddBudgetComponentRequestDTO(
        @NotBlank @Size(max = 64) String materialId,
        @NotNull @Positive BigDecimal allocatedAmount,
        @NotNull @PositiveOrZero BigDecimal maxRate,
        @NotNull RateBasis rateBasis,
        @Size(max = 255) String description) {
}
