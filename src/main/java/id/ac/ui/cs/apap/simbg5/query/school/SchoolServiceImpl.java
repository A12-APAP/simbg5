package id.ac.ui.cs.apap.simbg5.query.school;

import id.ac.ui.cs.apap.simbg5.client.Mbg2Client;
import id.ac.ui.cs.apap.simbg5.dto.response.school.SchoolResponseDTO;
import id.ac.ui.cs.apap.simbg5.exception.NotFoundException;
import id.ac.ui.cs.apap.simbg5.security.CurrentUser;
import id.ac.ui.cs.apap.simbg5.security.Role;
import id.ac.ui.cs.apap.simbg5.security.scope.SchoolScope;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;

@Service
public class SchoolServiceImpl implements SchoolService {

    private final Mbg2Client mbg2;
    private final SchoolScope schoolScope;

    public SchoolServiceImpl(Mbg2Client mbg2, SchoolScope schoolScope) {
        this.mbg2 = mbg2;
        this.schoolScope = schoolScope;
    }

    @Override
    public List<SchoolResponseDTO> getAllSchool(CurrentUser user) {
        if (!user.hasRole(Role.KEPALA_SPPG)) {
            return mbg2.listSekolah();
        }
        Set<String> schoolIds = schoolScope.getSchoolIds(user);
        if (schoolIds.isEmpty()) {
            return List.of();
        }
        return mbg2.listSekolah().stream().filter(school -> schoolIds.contains(school.id())).toList();
    }

    @Override
    public SchoolResponseDTO getSchoolById(CurrentUser user, String id) {
        if (user.hasRole(Role.KEPALA_SPPG)) {
            schoolScope.requireSchool(user, id);
        }
        return mbg2.findSekolah(id).orElseThrow(() -> new NotFoundException("Sekolah tidak ditemukan"));
    }
}
