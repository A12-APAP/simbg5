package id.ac.ui.cs.apap.simbg5.query.school;

import id.ac.ui.cs.apap.simbg5.dto.response.school.SchoolResponseDTO;
import id.ac.ui.cs.apap.simbg5.security.CurrentUser;
import java.util.List;

public interface SchoolService {

    List<SchoolResponseDTO> getAllSchool(CurrentUser user);

    SchoolResponseDTO getSchoolById(CurrentUser user, String id);
}
