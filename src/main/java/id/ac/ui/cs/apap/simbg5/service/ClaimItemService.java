package id.ac.ui.cs.apap.simbg5.service;

import id.ac.ui.cs.apap.simbg5.dto.request.claimitem.AddClaimItemRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.claimitem.ClaimItemResponseDTO;
import id.ac.ui.cs.apap.simbg5.security.CurrentUser;
import java.util.List;

public interface ClaimItemService {

    List<ClaimItemResponseDTO> getClaimItems(CurrentUser user, String claimId);

    ClaimItemResponseDTO getClaimItem(CurrentUser user, String claimId, String itemId);

    ClaimItemResponseDTO addItem(CurrentUser user, String claimId, AddClaimItemRequestDTO request);

    ClaimItemResponseDTO updateItem(CurrentUser user, String claimId, String id, AddClaimItemRequestDTO request);

    void deleteItem(CurrentUser user, String claimId, String id);
}
