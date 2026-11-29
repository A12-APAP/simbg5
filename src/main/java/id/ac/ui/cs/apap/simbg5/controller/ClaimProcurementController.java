package id.ac.ui.cs.apap.simbg5.controller;

import id.ac.ui.cs.apap.simbg5.client.Mbg4Client.PurchaseOrder;
import id.ac.ui.cs.apap.simbg5.dto.BaseResponseDTO;
import id.ac.ui.cs.apap.simbg5.security.CurrentUser;
import id.ac.ui.cs.apap.simbg5.service.ClaimService;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/claim/{claimId}/pengadaan")
@PreAuthorize("hasAnyRole('ADMIN', 'KOORDINATOR_BGN', 'KEPALA_SPPG')")
public class ClaimProcurementController {

    private final ClaimService claims;

    public ClaimProcurementController(ClaimService claims) {
        this.claims = claims;
    }

    @GetMapping
    public BaseResponseDTO<List<PurchaseOrder>> getOrders(CurrentUser user, @PathVariable String claimId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate tanggalAwal,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate tanggalAkhir) {
        List<PurchaseOrder> orders = claims.getProcurementOrders(user, claimId, tanggalAwal, tanggalAkhir);
        return BaseResponseDTO.ok(orders);
    }

    @GetMapping("/{orderId}")
    public BaseResponseDTO<PurchaseOrder> getOrder(CurrentUser user, @PathVariable String claimId,
                                                   @PathVariable String orderId) {
        PurchaseOrder order = claims.getProcurementOrder(user, claimId, orderId);
        return BaseResponseDTO.ok(order);
    }
}
