package id.ac.ui.cs.apap.simbg5.controller;

import id.ac.ui.cs.apap.simbg5.dto.BaseResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.BudgetComponentRequest;
import id.ac.ui.cs.apap.simbg5.dto.BudgetComponentResponse;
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
    public BaseResponseDTO<List<BudgetComponentResponse>> list(@PathVariable String anggaranId) {
        return BaseResponseDTO.ok(components.list(anggaranId));
    }

    @GetMapping("/{id}")
    public BaseResponseDTO<BudgetComponentResponse> detail(@PathVariable String anggaranId, @PathVariable String id) {
        return BaseResponseDTO.ok(components.detail(anggaranId, id));
    }

    @PostMapping
    public ResponseEntity<BaseResponseDTO<BudgetComponentResponse>> create(
            @PathVariable String anggaranId, @Valid @RequestBody BudgetComponentRequest request) {
        return BaseResponseDTO.of(HttpStatus.CREATED, "Komponen anggaran berhasil dibuat",
                components.create(anggaranId, request)).toResponseEntity();
    }

    @PutMapping("/{id}")
    public BaseResponseDTO<BudgetComponentResponse> update(@PathVariable String anggaranId, @PathVariable String id,
                                                           @Valid @RequestBody BudgetComponentRequest request) {
        return BaseResponseDTO.ok(components.update(anggaranId, id, request));
    }
}
