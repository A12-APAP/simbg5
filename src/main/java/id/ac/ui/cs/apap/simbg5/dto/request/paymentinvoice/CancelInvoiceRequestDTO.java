package id.ac.ui.cs.apap.simbg5.dto.request.paymentinvoice;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CancelInvoiceRequestDTO(@NotBlank @Size(max = 255) String reason) {
}
