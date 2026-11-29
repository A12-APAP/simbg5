package id.ac.ui.cs.apap.simbg5.dto.response.claimitem;

public record ClaimItemResponseDTO(String id, String budgetComponentId, String description, int quantity,
                   long unitPrice, long amount) {
}
