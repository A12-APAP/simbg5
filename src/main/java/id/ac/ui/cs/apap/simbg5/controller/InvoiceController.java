package id.ac.ui.cs.apap.simbg5.controller;

import id.ac.ui.cs.apap.simbg5.dto.BaseResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.request.paymentinvoice.CancelInvoiceRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.request.paymentinvoice.CreateInvoiceRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.paymentinvoice.InvoiceDetailResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.paymentinvoice.InvoiceResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.paymentinvoice.InvoiceStatisticResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.request.paymentinvoice.RecordPaymentRequestDTO;
import id.ac.ui.cs.apap.simbg5.security.CurrentUser;
import id.ac.ui.cs.apap.simbg5.service.PaymentInvoiceService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/invoice")
@Tag(name = "Tagihan")
public class InvoiceController {

    private static final String READ = "hasAnyRole('ADMIN', 'KOORDINATOR_BGN', 'KEPALA_SPPG')";
    private static final String MANAGE = "hasAnyRole('ADMIN', 'KOORDINATOR_BGN')";

    private final PaymentInvoiceService invoiceService;

    public InvoiceController(PaymentInvoiceService invoiceService) {
        this.invoiceService = invoiceService;
    }

    @GetMapping
    @PreAuthorize(READ)
    public BaseResponseDTO<List<InvoiceResponseDTO>> getAllInvoices(CurrentUser user) {
        return BaseResponseDTO.ok(invoiceService.getAllInvoices(user));
    }

    @GetMapping("/{invoiceNumber}")
    @PreAuthorize(READ)
    public BaseResponseDTO<InvoiceDetailResponseDTO> getInvoice(CurrentUser user, @PathVariable String invoiceNumber) {
        return BaseResponseDTO.ok(invoiceService.getInvoiceByNumber(user, invoiceNumber));
    }

    @GetMapping("/statistik")
    @PreAuthorize(MANAGE)
    public BaseResponseDTO<InvoiceStatisticResponseDTO> getStatistics() {
        return BaseResponseDTO.ok(invoiceService.getStatistics());
    }

    @PostMapping
    @PreAuthorize(MANAGE)
    public ResponseEntity<BaseResponseDTO<InvoiceDetailResponseDTO>> createInvoice(CurrentUser user,
            @Valid @RequestBody CreateInvoiceRequestDTO request) {
        return BaseResponseDTO.of(HttpStatus.CREATED, "Invoice berhasil diterbitkan",
                invoiceService.createInvoice(user, request)).toResponseEntity();
    }

    @PostMapping("/{invoiceNumber}/pembayaran")
    @PreAuthorize(MANAGE)
    public ResponseEntity<BaseResponseDTO<InvoiceDetailResponseDTO>> recordPayment(CurrentUser user,
            @PathVariable String invoiceNumber, @Valid @RequestBody RecordPaymentRequestDTO request) {
        return BaseResponseDTO.of(HttpStatus.CREATED, "Pembayaran berhasil dicatat",
                invoiceService.recordPayment(user, invoiceNumber, request)).toResponseEntity();
    }

    @PatchMapping("/{invoiceNumber}/batal")
    @PreAuthorize(MANAGE)
    public BaseResponseDTO<InvoiceDetailResponseDTO> cancelInvoice(CurrentUser user, @PathVariable String invoiceNumber,
            @Valid @RequestBody CancelInvoiceRequestDTO request) {
        return BaseResponseDTO.ok(invoiceService.cancelInvoice(user, invoiceNumber, request));
    }
}
