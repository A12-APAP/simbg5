package id.ac.ui.cs.apap.simbg5.dto.request.dendainsiden;

import jakarta.validation.constraints.NotBlank;

public record CancelDendaRequestDTO(@NotBlank String cancellationReason) {
}
