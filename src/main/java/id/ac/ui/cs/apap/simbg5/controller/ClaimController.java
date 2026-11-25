package id.ac.ui.cs.apap.simbg5.controller;

import id.ac.ui.cs.apap.simbg5.dto.BaseResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.ClaimDtos;
import id.ac.ui.cs.apap.simbg5.security.CurrentUser;
import id.ac.ui.cs.apap.simbg5.service.ClaimService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/claim")
@Tag(name = "Klaim anggaran")
public class ClaimController {

    private static final String READ = "hasAnyRole('ADMIN', 'KOORDINATOR_BGN', 'KEPALA_SPPG')";
    private static final String SUBMIT = "hasAnyRole('ADMIN', 'KEPALA_SPPG')";
    private static final String PROCESS = "hasAnyRole('ADMIN', 'KOORDINATOR_BGN')";
    private static final String CHANGE_STATUS = "(#request.status().name() == 'DIAJUKAN' and " + SUBMIT + ")"
            + " or ((#request.status().name() == 'DISETUJUI' or #request.status().name() == 'DITOLAK') and "
            + PROCESS + ")";

    private final ClaimService claims;

    public ClaimController(ClaimService claims) {
        this.claims = claims;
    }

    @GetMapping
    @PreAuthorize(READ)
    public BaseResponseDTO<List<ClaimDtos.Summary>> list(CurrentUser user) {
        return BaseResponseDTO.ok(claims.list(user));
    }

    @GetMapping("/{id}")
    @PreAuthorize(READ)
    public BaseResponseDTO<ClaimDtos.Detail> detail(CurrentUser user, @PathVariable String id) {
        return BaseResponseDTO.ok(claims.detail(user, id));
    }

    @PostMapping
    @PreAuthorize(SUBMIT)
    public ResponseEntity<BaseResponseDTO<ClaimDtos.Detail>> create(
            CurrentUser user, @Valid @RequestBody ClaimDtos.Create request) {
        return BaseResponseDTO.of(HttpStatus.CREATED, "Draf klaim dibuat", claims.create(user, request))
                .toResponseEntity();
    }

    @PutMapping("/{id}")
    @PreAuthorize(SUBMIT)
    public BaseResponseDTO<ClaimDtos.Detail> update(
            CurrentUser user, @PathVariable String id, @Valid @RequestBody ClaimDtos.Edit request) {
        return BaseResponseDTO.ok(claims.update(user, id, request));
    }

    @PostMapping("/{id}/item")
    @PreAuthorize(SUBMIT)
    public ResponseEntity<BaseResponseDTO<ClaimDtos.Item>> addItem(
            CurrentUser user, @PathVariable String id, @Valid @RequestBody ClaimDtos.ItemRequest request) {
        return BaseResponseDTO.of(HttpStatus.CREATED, "Item klaim ditambahkan", claims.addItem(user, id, request))
                .toResponseEntity();
    }

    @PutMapping("/{id}/item/{itemId}")
    @PreAuthorize(SUBMIT)
    public BaseResponseDTO<ClaimDtos.Item> updateItem(CurrentUser user, @PathVariable String id,
            @PathVariable String itemId, @Valid @RequestBody ClaimDtos.ItemRequest request) {
        return BaseResponseDTO.ok(claims.updateItem(user, id, itemId, request));
    }

    @DeleteMapping("/{id}/item/{itemId}")
    @PreAuthorize(SUBMIT)
    public BaseResponseDTO<Void> deleteItem(CurrentUser user, @PathVariable String id, @PathVariable String itemId) {
        claims.deleteItem(user, id, itemId);
        return BaseResponseDTO.of(HttpStatus.OK, "Item klaim dihapus", null);
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize(CHANGE_STATUS)
    public BaseResponseDTO<ClaimDtos.Detail> process(
            CurrentUser user, @PathVariable String id, @Valid @RequestBody ClaimDtos.StatusRequest request) {
        return BaseResponseDTO.ok(claims.process(user, id, request));
    }
}
