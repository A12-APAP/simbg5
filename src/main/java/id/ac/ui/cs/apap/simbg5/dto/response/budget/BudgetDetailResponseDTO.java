package id.ac.ui.cs.apap.simbg5.dto.response.budget;

import id.ac.ui.cs.apap.simbg5.dto.response.budgetcomponent.BudgetComponentResponseDTO;
import java.util.List;

public record BudgetDetailResponseDTO(BudgetResponseDTO anggaran, List<BudgetComponentResponseDTO> komponen) {
}
