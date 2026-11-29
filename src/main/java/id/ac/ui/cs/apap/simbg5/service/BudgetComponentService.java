package id.ac.ui.cs.apap.simbg5.service;

import id.ac.ui.cs.apap.simbg5.dto.request.budgetcomponent.AddBudgetComponentRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.budgetcomponent.BudgetComponentResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.budgetcomponent.MaterialChoiceResponseDTO;
import id.ac.ui.cs.apap.simbg5.model.BudgetComponent;
import id.ac.ui.cs.apap.simbg5.security.CurrentUser;
import java.util.List;

public interface BudgetComponentService {

    BudgetComponent getComponentForClaim(String budgetId, String componentId);

    void validateCapacity(BudgetComponent component, long requested, String excludedItem, String excludedClaim);

    List<BudgetComponentResponseDTO> getBudgetComponentsByBudgetId(String budgetId);

    List<BudgetComponentResponseDTO> getClaimComponents(CurrentUser user, String budgetId);

    BudgetComponentResponseDTO getBudgetComponentById(String budgetId, String id);

    List<MaterialChoiceResponseDTO> getMaterialChoices(String budgetId);

    BudgetComponentResponseDTO addBudgetComponent(String budgetId, AddBudgetComponentRequestDTO request);

    BudgetComponentResponseDTO updateBudgetComponent(String budgetId, String id, AddBudgetComponentRequestDTO request);
}
