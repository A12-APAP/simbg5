package id.ac.ui.cs.apap.simbg5.service;

import id.ac.ui.cs.apap.simbg5.client.Mbg4Client.PurchaseOrder;
import id.ac.ui.cs.apap.simbg5.dto.request.claim.AddClaimRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.request.claim.ChangeClaimStatusRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.claim.ClaimDetailResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.claim.ClaimResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.request.claim.UpdateClaimRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.claim.InternalClaimResponseDTO;
import id.ac.ui.cs.apap.simbg5.model.Claim;
import id.ac.ui.cs.apap.simbg5.security.CurrentUser;
import java.time.LocalDate;
import java.util.List;

public interface ClaimService {

    Claim findClaim(CurrentUser user, String id);

    Claim findDraft(CurrentUser user, String id);

    Claim lockDraft(CurrentUser user, String id);

    void validateReservation(Claim claim);

    List<ClaimResponseDTO> getAllClaims(CurrentUser user);

    ClaimDetailResponseDTO getClaimById(CurrentUser user, String id);

    ClaimDetailResponseDTO getClaimForInvoice(CurrentUser user, String id);

    InternalClaimResponseDTO getInternalClaimById(String id);

    List<PurchaseOrder> getProcurementOrders(CurrentUser user, String claimId, LocalDate from, LocalDate to);

    PurchaseOrder getProcurementOrder(CurrentUser user, String claimId, String orderId);

    ClaimDetailResponseDTO createClaim(CurrentUser user, AddClaimRequestDTO request);

    ClaimDetailResponseDTO updateClaim(CurrentUser user, String id, UpdateClaimRequestDTO request);

    ClaimDetailResponseDTO changeStatus(CurrentUser user, String id,
            ChangeClaimStatusRequestDTO request);
}
