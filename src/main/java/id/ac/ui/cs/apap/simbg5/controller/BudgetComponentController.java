package id.ac.ui.cs.apap.simbg5.controller;

import id.ac.ui.cs.apap.simbg5.dto.BaseResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.request.budgetcomponent.AddBudgetComponentRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.budgetcomponent.BudgetComponentResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.budgetcomponent.MaterialChoiceResponseDTO;
import id.ac.ui.cs.apap.simbg5.service.BudgetComponentService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/anggaran/{anggaranId}/komponen")
@Tag(name = "Komponen anggaran")
@PreAuthorize("hasAnyRole('ADMIN', 'KOORDINATOR_BGN')")
public class BudgetComponentController {

    private final BudgetComponentService components;

    public BudgetComponentController(BudgetComponentService components) {
        this.components = components;
    }

    @GetMapping
    public BaseResponseDTO<List<BudgetComponentResponseDTO>> getBudgetComponentsByBudgetId(
            @PathVariable String anggaranId) {
        return BaseResponseDTO.ok(components.getBudgetComponentsByBudgetId(anggaranId));
    }

    @GetMapping("/{id}")
    public BaseResponseDTO<BudgetComponentResponseDTO> getBudgetComponentById(
            @PathVariable String anggaranId, @PathVariable String id) {
        return BaseResponseDTO.ok(components.getBudgetComponentById(anggaranId, id));
    }

    @GetMapping("/bahan-baku")
    public BaseResponseDTO<List<MaterialChoiceResponseDTO>> getMaterialChoices(@PathVariable String anggaranId) {
        return BaseResponseDTO.ok(components.getMaterialChoices(anggaranId));
    }

    @PostMapping
    public ResponseEntity<BaseResponseDTO<BudgetComponentResponseDTO>> addBudgetComponent(
            @PathVariable String anggaranId, @Valid @RequestBody AddBudgetComponentRequestDTO request) {
        return BaseResponseDTO.of(HttpStatus.CREATED, "Komponen anggaran berhasil dibuat",
                components.addBudgetComponent(anggaranId, request)).toResponseEntity();
    }

    @PutMapping("/{id}")
    public BaseResponseDTO<BudgetComponentResponseDTO> updateBudgetComponent(
            @PathVariable String anggaranId, @PathVariable String id,
                                                           @Valid @RequestBody AddBudgetComponentRequestDTO request) {
        return BaseResponseDTO.ok(components.updateBudgetComponent(anggaranId, id, request));
    }
}
