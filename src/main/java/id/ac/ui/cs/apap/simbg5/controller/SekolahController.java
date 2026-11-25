package id.ac.ui.cs.apap.simbg5.controller;

import id.ac.ui.cs.apap.simbg5.dto.BaseResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.SekolahResponse;
import id.ac.ui.cs.apap.simbg5.security.CurrentUser;
import id.ac.ui.cs.apap.simbg5.service.SekolahService;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/sekolah")
@Tag(name = "Sekolah")
@PreAuthorize("hasAnyRole('ADMIN', 'KOORDINATOR_BGN', 'KEPALA_SPPG')")
public class SekolahController {

    private final SekolahService schools;

    public SekolahController(SekolahService schools) {
        this.schools = schools;
    }

    @GetMapping
    public BaseResponseDTO<List<SekolahResponse>> list(CurrentUser user) {
        return BaseResponseDTO.ok(schools.list(user));
    }

    @GetMapping("/{id}")
    public BaseResponseDTO<SekolahResponse> detail(CurrentUser user, @PathVariable String id) {
        return BaseResponseDTO.ok(schools.detail(user, id));
    }
}
