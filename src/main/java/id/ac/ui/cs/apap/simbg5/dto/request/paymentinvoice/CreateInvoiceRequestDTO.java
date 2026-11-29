package id.ac.ui.cs.apap.simbg5.dto.request.paymentinvoice;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record CreateInvoiceRequestDTO(@NotBlank @Size(max = 24) String claimId,
        @NotNull LocalDate invoiceDate, @NotNull LocalDate dueDate) {
}
