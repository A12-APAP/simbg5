package id.ac.ui.cs.apap.simbg5.controller;

import id.ac.ui.cs.apap.simbg5.dto.BaseResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.budgetcomponent.BudgetComponentResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.budget.BudgetResponseDTO;
import id.ac.ui.cs.apap.simbg5.security.CurrentUser;
import id.ac.ui.cs.apap.simbg5.service.BudgetComponentService;
import id.ac.ui.cs.apap.simbg5.service.BudgetService;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/claim/anggaran")
@PreAuthorize("hasAnyRole('ADMIN', 'KEPALA_SPPG')")
public class ClaimSelectionController {

    private final BudgetService budgets;
    private final BudgetComponentService components;

    public ClaimSelectionController(BudgetService budgets, BudgetComponentService components) {
        this.budgets = budgets;
        this.components = components;
    }

    @GetMapping
    public BaseResponseDTO<List<BudgetResponseDTO>> getBudgets(CurrentUser user) {
        List<BudgetResponseDTO> response = budgets.getClaimBudgets(user);
        return BaseResponseDTO.ok(response);
    }

    @GetMapping("/{budgetId}/komponen")
    public BaseResponseDTO<List<BudgetComponentResponseDTO>> getBudgetComponents(
            CurrentUser user, @PathVariable String budgetId) {
        List<BudgetComponentResponseDTO> response = components.getClaimComponents(user, budgetId);
        return BaseResponseDTO.ok(response);
    }
}
