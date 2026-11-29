package id.ac.ui.cs.apap.simbg5.controller;

import id.ac.ui.cs.apap.simbg5.dto.BaseResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.buktipengeluaran.BuktiPengeluaranResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.buktipengeluaran.BuktiPengeluaranResponseDTO.Download;
import id.ac.ui.cs.apap.simbg5.dto.response.buktipengeluaran.BuktiPengeluaranResponseDTO.ListResponse;
import id.ac.ui.cs.apap.simbg5.security.CurrentUser;
import id.ac.ui.cs.apap.simbg5.service.BuktiPengeluaranService;
import java.io.InputStream;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/claim/{claimId}/item/{itemId}/bukti-pengeluaran")
public class BuktiPengeluaranController {

    private static final String READ = "hasAnyRole('ADMIN', 'KOORDINATOR_BGN', 'KEPALA_SPPG')";
    private static final String WRITE = "hasAnyRole('ADMIN', 'KEPALA_SPPG')";

    private final BuktiPengeluaranService service;

    public BuktiPengeluaranController(BuktiPengeluaranService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize(READ)
    public BaseResponseDTO<ListResponse> list(CurrentUser user, @PathVariable String claimId,
                                               @PathVariable String itemId) {
        ListResponse documents = service.list(user, claimId, itemId);
        return BaseResponseDTO.ok(documents);
    }

    @GetMapping("/{id}")
    @PreAuthorize(READ)
    public ResponseEntity<BaseResponseDTO<Download>> download(CurrentUser user, @PathVariable String claimId,
            @PathVariable String itemId, @PathVariable String id) {
        Download document = service.download(user, claimId, itemId, id);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(BaseResponseDTO.ok(document));
    }

    @PostMapping
    @PreAuthorize(WRITE)
    public ResponseEntity<BaseResponseDTO<BuktiPengeluaranResponseDTO>> upload(CurrentUser user,
            @PathVariable String claimId, @PathVariable String itemId, @RequestParam String namaFile,
            InputStream file) {
        BuktiPengeluaranResponseDTO document = service.upload(user, claimId, itemId, namaFile, file);
        return BaseResponseDTO.of(HttpStatus.CREATED, "Bukti pengeluaran berhasil diunggah", document)
                .toResponseEntity();
    }
}
