package id.ac.ui.cs.apap.simbg5.controller;

import id.ac.ui.cs.apap.simbg5.dto.BaseResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.school.SchoolResponseDTO;
import id.ac.ui.cs.apap.simbg5.query.school.SchoolService;
import id.ac.ui.cs.apap.simbg5.security.CurrentUser;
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
public class SchoolController {

    private final SchoolService schools;

    public SchoolController(SchoolService schools) {
        this.schools = schools;
    }

    @GetMapping
    public BaseResponseDTO<List<SchoolResponseDTO>> getAllSchool(CurrentUser user) {
        return BaseResponseDTO.ok(schools.getAllSchool(user));
    }

    @GetMapping("/{id}")
    public BaseResponseDTO<SchoolResponseDTO> getSchoolById(CurrentUser user, @PathVariable String id) {
        return BaseResponseDTO.ok(schools.getSchoolById(user, id));
    }
}
