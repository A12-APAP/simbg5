package id.ac.ui.cs.apap.simbg5.controller;

import id.ac.ui.cs.apap.simbg5.dto.BaseResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.request.claimitem.AddClaimItemRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.request.claim.AddClaimRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.request.claim.ChangeClaimStatusRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.claim.ClaimDetailResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.claimitem.ClaimItemResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.claim.ClaimResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.request.claim.UpdateClaimRequestDTO;
import id.ac.ui.cs.apap.simbg5.security.CurrentUser;
import id.ac.ui.cs.apap.simbg5.service.ClaimItemService;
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
    private static final String TARGET = "#request.status().name()";
    private static final String CHANGE_STATUS =
            "((" + TARGET + " == 'DIAJUKAN' or " + TARGET + " == 'DRAFT' or " + TARGET + " == 'DIBATALKAN') and "
            + SUBMIT + ") or ((" + TARGET + " == 'DIVERIFIKASI' or " + TARGET + " == 'DISETUJUI' or "
            + TARGET + " == 'DITOLAK') and " + PROCESS + ")";

    private final ClaimService claims;
    private final ClaimItemService items;

    public ClaimController(ClaimService claims, ClaimItemService items) {
        this.claims = claims;
        this.items = items;
    }

    @GetMapping
    @PreAuthorize(READ)
    public BaseResponseDTO<List<ClaimResponseDTO>> getAllClaims(CurrentUser user) {
        return BaseResponseDTO.ok(claims.getAllClaims(user));
    }

    @GetMapping("/{id}")
    @PreAuthorize(READ)
    public BaseResponseDTO<ClaimDetailResponseDTO> getClaim(CurrentUser user, @PathVariable String id) {
        return BaseResponseDTO.ok(claims.getClaimById(user, id));
    }

    @PostMapping
    @PreAuthorize(SUBMIT)
    public ResponseEntity<BaseResponseDTO<ClaimDetailResponseDTO>> createClaim(
            CurrentUser user, @Valid @RequestBody AddClaimRequestDTO request) {
        return BaseResponseDTO.of(HttpStatus.CREATED, "Draf klaim dibuat", claims.createClaim(user, request))
                .toResponseEntity();
    }

    @PutMapping("/{id}")
    @PreAuthorize(SUBMIT)
    public BaseResponseDTO<ClaimDetailResponseDTO> updateClaim(
            CurrentUser user, @PathVariable String id, @Valid @RequestBody UpdateClaimRequestDTO request) {
        return BaseResponseDTO.ok(claims.updateClaim(user, id, request));
    }

    @GetMapping("/{id}/item")
    @PreAuthorize(READ)
    public BaseResponseDTO<List<ClaimItemResponseDTO>> getClaimItems(CurrentUser user, @PathVariable String id) {
        return BaseResponseDTO.ok(items.getClaimItems(user, id));
    }

    @GetMapping("/{id}/item/{itemId}")
    @PreAuthorize(READ)
    public BaseResponseDTO<ClaimItemResponseDTO> getClaimItem(CurrentUser user, @PathVariable String id,
            @PathVariable String itemId) {
        return BaseResponseDTO.ok(items.getClaimItem(user, id, itemId));
    }

    @PostMapping("/{id}/item")
    @PreAuthorize(SUBMIT)
    public ResponseEntity<BaseResponseDTO<ClaimItemResponseDTO>> addItem(
            CurrentUser user, @PathVariable String id, @Valid @RequestBody AddClaimItemRequestDTO request) {
        return BaseResponseDTO.of(HttpStatus.CREATED, "Item klaim ditambahkan", items.addItem(user, id, request))
                .toResponseEntity();
    }

    @PutMapping("/{id}/item/{itemId}")
    @PreAuthorize(SUBMIT)
    public BaseResponseDTO<ClaimItemResponseDTO> updateItem(CurrentUser user, @PathVariable String id,
            @PathVariable String itemId, @Valid @RequestBody AddClaimItemRequestDTO request) {
        return BaseResponseDTO.ok(items.updateItem(user, id, itemId, request));
    }

    @DeleteMapping("/{id}/item/{itemId}")
    @PreAuthorize(SUBMIT)
    public BaseResponseDTO<Void> deleteItem(CurrentUser user, @PathVariable String id, @PathVariable String itemId) {
        items.deleteItem(user, id, itemId);
        return BaseResponseDTO.of(HttpStatus.OK, "Item klaim dihapus", null);
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize(CHANGE_STATUS)
    public BaseResponseDTO<ClaimDetailResponseDTO> changeStatus(
            CurrentUser user, @PathVariable String id, @Valid @RequestBody ChangeClaimStatusRequestDTO request) {
        return BaseResponseDTO.ok(claims.changeStatus(user, id, request));
    }
}
