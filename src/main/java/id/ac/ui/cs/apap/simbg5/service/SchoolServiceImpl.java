package id.ac.ui.cs.apap.simbg5.service;

import id.ac.ui.cs.apap.simbg5.client.Mbg2Client;
import id.ac.ui.cs.apap.simbg5.dto.SchoolResponseDTO;
import id.ac.ui.cs.apap.simbg5.exception.ForbiddenException;
import id.ac.ui.cs.apap.simbg5.exception.NotFoundException;
import id.ac.ui.cs.apap.simbg5.security.CurrentUser;
import id.ac.ui.cs.apap.simbg5.security.Role;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class SchoolServiceImpl implements SchoolService {

    private final Mbg2Client mbg2;

    public SchoolServiceImpl(Mbg2Client mbg2) {
        this.mbg2 = mbg2;
    }

    @Override
    public List<SchoolResponseDTO> getAllSchool(CurrentUser user) {
        requireSchoolScope(user);
        return mbg2.listSekolah();
    }

    @Override
    public SchoolResponseDTO getSchoolById(CurrentUser user, String id) {
        requireSchoolScope(user);
        return mbg2.findSekolah(id).orElseThrow(() -> new NotFoundException("Sekolah tidak ditemukan"));
    }

    private static void requireSchoolScope(CurrentUser user) {
        if (user.hasRole(Role.KEPALA_SPPG)) {
            throw new ForbiddenException("Cakupan sekolah untuk Kepala SPPG belum ditetapkan");
        }
    }
}
