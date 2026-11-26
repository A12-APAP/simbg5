package id.ac.ui.cs.apap.simbg5.service;

import id.ac.ui.cs.apap.simbg5.dto.SchoolResponseDTO;
import id.ac.ui.cs.apap.simbg5.security.CurrentUser;
import java.util.List;

public interface SchoolService {

    List<SchoolResponseDTO> getAllSchool(CurrentUser user);

    SchoolResponseDTO getSchoolById(CurrentUser user, String id);
}
