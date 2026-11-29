package id.ac.ui.cs.apap.simbg5.query.school;

import id.ac.ui.cs.apap.simbg5.dto.response.school.SchoolResponseDTO;
import java.util.List;

public interface SchoolService {

    List<SchoolResponseDTO> getAllSchool();

    SchoolResponseDTO getSchoolById(String id);
}
