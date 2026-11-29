package id.ac.ui.cs.apap.simbg5.dto.request.paymentinvoice;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

public record RecordPaymentRequestDTO(@NotNull @Positive BigDecimal amount, @NotNull LocalDate paymentDate,
        @NotBlank @Size(max = 120) String transactionReference) {
}
