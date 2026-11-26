package id.ac.ui.cs.apap.simbg5.service;

import id.ac.ui.cs.apap.simbg5.dto.BudgetResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.AddBudgetRequestDTO;
import java.util.List;

public interface BudgetService {

    List<BudgetResponseDTO> getAllBudget();

    BudgetResponseDTO getBudgetById(String id);

    BudgetResponseDTO createBudget(AddBudgetRequestDTO request);
}
