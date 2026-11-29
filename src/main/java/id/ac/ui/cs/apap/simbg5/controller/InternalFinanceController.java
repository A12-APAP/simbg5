package id.ac.ui.cs.apap.simbg5.controller;

import id.ac.ui.cs.apap.simbg5.dto.BaseResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.budget.BudgetDetailResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.budget.BudgetRealizationResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.budget.BudgetResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.claim.InternalClaimResponseDTO;
import id.ac.ui.cs.apap.simbg5.service.BudgetService;
import id.ac.ui.cs.apap.simbg5.service.ClaimService;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/internal")
public class InternalFinanceController {

    private final BudgetService budgets;
    private final ClaimService claims;

    public InternalFinanceController(BudgetService budgets, ClaimService claims) {
        this.budgets = budgets;
        this.claims = claims;
    }

    @GetMapping("/anggaran")
    public BaseResponseDTO<List<BudgetResponseDTO>> getInternalBudgets(
            @RequestParam(required = false) String sekolahId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate tanggalAwal,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate tanggalAkhir) {
        return BaseResponseDTO.ok(budgets.getInternalBudgets(sekolahId, tanggalAwal, tanggalAkhir));
    }

    @GetMapping("/serapan")
    public BaseResponseDTO<BudgetRealizationResponseDTO> getBudgetRealization(
            @RequestParam(required = false) String sekolahId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate tanggalAwal,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate tanggalAkhir) {
        return BaseResponseDTO.ok(budgets.getBudgetRealization(sekolahId, tanggalAwal, tanggalAkhir));
    }

    @GetMapping("/anggaran/{id}")
    public BaseResponseDTO<BudgetDetailResponseDTO> getBudgetById(@PathVariable String id) {
        BudgetDetailResponseDTO budget = budgets.getInternalBudgetById(id);
        return BaseResponseDTO.ok(budget);
    }

    @GetMapping("/claim/{id}")
    public BaseResponseDTO<InternalClaimResponseDTO> getClaimById(@PathVariable String id) {
        InternalClaimResponseDTO claim = claims.getInternalClaimById(id);
        return BaseResponseDTO.ok(claim);
    }
}
