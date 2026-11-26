package id.ac.ui.cs.apap.simbg5.service;

import id.ac.ui.cs.apap.simbg5.dto.AddBudgetComponentRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.BudgetComponentResponseDTO;
import java.util.List;

public interface BudgetComponentService {

    List<BudgetComponentResponseDTO> getBudgetComponentsByBudgetId(String budgetId);

    BudgetComponentResponseDTO getBudgetComponentById(String budgetId, String id);

    BudgetComponentResponseDTO addBudgetComponent(String budgetId, AddBudgetComponentRequestDTO request);

    BudgetComponentResponseDTO updateBudgetComponent(String budgetId, String id, AddBudgetComponentRequestDTO request);
}
