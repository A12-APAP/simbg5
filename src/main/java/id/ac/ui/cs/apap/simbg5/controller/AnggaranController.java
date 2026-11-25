package id.ac.ui.cs.apap.simbg5.controller;

import id.ac.ui.cs.apap.simbg5.dto.AnggaranRequest;
import id.ac.ui.cs.apap.simbg5.dto.AnggaranResponse;
import id.ac.ui.cs.apap.simbg5.dto.BaseResponseDTO;
import id.ac.ui.cs.apap.simbg5.service.AnggaranService;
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
public class AnggaranController {

    private final AnggaranService budgets;

    public AnggaranController(AnggaranService budgets) {
        this.budgets = budgets;
    }

    @GetMapping
    public BaseResponseDTO<List<AnggaranResponse>> list() {
        return BaseResponseDTO.ok(budgets.list());
    }

    @GetMapping("/{id}")
    public BaseResponseDTO<AnggaranResponse> detail(@PathVariable String id) {
        return BaseResponseDTO.ok(budgets.detail(id));
    }

    @PostMapping
    public ResponseEntity<BaseResponseDTO<AnggaranResponse>> create(@Valid @RequestBody AnggaranRequest request) {
        return BaseResponseDTO.of(HttpStatus.CREATED, "Anggaran berhasil dibuat", budgets.create(request))
                .toResponseEntity();
    }
}
