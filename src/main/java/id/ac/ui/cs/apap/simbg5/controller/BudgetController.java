package id.ac.ui.cs.apap.simbg5.controller;

import id.ac.ui.cs.apap.simbg5.dto.request.budget.AddBudgetRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.budget.BudgetResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.BaseResponseDTO;
import id.ac.ui.cs.apap.simbg5.service.BudgetService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/anggaran")
@Tag(name = "Anggaran")
@PreAuthorize("hasAnyRole('ADMIN', 'KOORDINATOR_BGN')")
public class BudgetController {

    private final BudgetService budgets;

    public BudgetController(BudgetService budgets) {
        this.budgets = budgets;
    }

    @GetMapping
    public BaseResponseDTO<List<BudgetResponseDTO>> getAllBudgets() {
        return BaseResponseDTO.ok(budgets.getAllBudget());
    }

    @GetMapping("/{id}")
    public BaseResponseDTO<BudgetResponseDTO> getBudgetById(@PathVariable String id) {
        return BaseResponseDTO.ok(budgets.getBudgetById(id));
    }

    @PostMapping
    public ResponseEntity<BaseResponseDTO<BudgetResponseDTO>> createBudget(
            @Valid @RequestBody AddBudgetRequestDTO request) {
        return BaseResponseDTO.of(HttpStatus.CREATED, "Anggaran berhasil dibuat", budgets.createBudget(request))
                .toResponseEntity();
    }
}
