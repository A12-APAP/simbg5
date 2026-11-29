package id.ac.ui.cs.apap.simbg5.dto.response.budgetcomponent;

import id.ac.ui.cs.apap.simbg5.model.RateBasis;
import java.time.OffsetDateTime;

public record BudgetComponentResponseDTO(
        String id, String anggaranId, String materialId, String componentName, long allocatedAmount,
        long maxRate, RateBasis rateBasis, String description, OffsetDateTime createdAt, OffsetDateTime updatedAt) {
}
