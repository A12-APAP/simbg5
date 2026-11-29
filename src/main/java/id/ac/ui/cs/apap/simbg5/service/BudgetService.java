package id.ac.ui.cs.apap.simbg5.service;

import id.ac.ui.cs.apap.simbg5.dto.response.budget.BudgetResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.request.budget.AddBudgetRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.budget.BudgetDetailResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.budget.BudgetRealizationResponseDTO;
import id.ac.ui.cs.apap.simbg5.model.Budget;
import id.ac.ui.cs.apap.simbg5.security.CurrentUser;
import java.math.BigInteger;
import java.time.LocalDate;
import java.util.List;

public interface BudgetService {

    BigInteger getTotalBudgetAmount();

    Budget lockBudget(String id);

    void requireScope(CurrentUser user, String id);

    List<BudgetResponseDTO> getAllBudget();

    List<BudgetResponseDTO> getClaimBudgets(CurrentUser user);

    BudgetResponseDTO getBudgetById(String id);

    List<BudgetResponseDTO> getInternalBudgets(String schoolId, LocalDate from, LocalDate to);

    BudgetRealizationResponseDTO getBudgetRealization(String schoolId, LocalDate from, LocalDate to);

    BudgetDetailResponseDTO getInternalBudgetById(String id);

    BudgetResponseDTO createBudget(AddBudgetRequestDTO request);
}
