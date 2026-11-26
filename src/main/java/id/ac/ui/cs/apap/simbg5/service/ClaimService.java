package id.ac.ui.cs.apap.simbg5.service;

import id.ac.ui.cs.apap.simbg5.dto.ClaimDtos.AddClaimItemRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.ClaimDtos.AddClaimRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.ClaimDtos.ChangeClaimStatusRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.ClaimDtos.ClaimDetailResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.ClaimDtos.ClaimItemResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.ClaimDtos.ClaimResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.ClaimDtos.UpdateClaimRequestDTO;
import id.ac.ui.cs.apap.simbg5.security.CurrentUser;
import java.util.List;

public interface ClaimService {

    List<ClaimResponseDTO> getAllClaims(CurrentUser user);

    ClaimDetailResponseDTO getClaimById(CurrentUser user, String id);

    ClaimDetailResponseDTO createClaim(CurrentUser user, AddClaimRequestDTO request);

    ClaimDetailResponseDTO updateClaim(CurrentUser user, String id, UpdateClaimRequestDTO request);

    ClaimItemResponseDTO addItem(CurrentUser user, String claimId, AddClaimItemRequestDTO request);

    ClaimItemResponseDTO updateItem(CurrentUser user, String claimId, String id,
                                        AddClaimItemRequestDTO request);

    void deleteItem(CurrentUser user, String claimId, String id);

    ClaimDetailResponseDTO changeStatus(CurrentUser user, String id,
            ChangeClaimStatusRequestDTO request);
}
