package id.ac.ui.cs.apap.simbg5.query.school;

import id.ac.ui.cs.apap.simbg5.client.Mbg2Client;
import id.ac.ui.cs.apap.simbg5.dto.response.school.SchoolResponseDTO;
import id.ac.ui.cs.apap.simbg5.exception.NotFoundException;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class SchoolServiceImpl implements SchoolService {

    private final Mbg2Client mbg2;

    public SchoolServiceImpl(Mbg2Client mbg2) {
        this.mbg2 = mbg2;
    }

    @Override
    public List<SchoolResponseDTO> getAllSchool() {
        return mbg2.listSekolah();
    }

    @Override
    public SchoolResponseDTO getSchoolById(String id) {
        return mbg2.findSekolah(id).orElseThrow(() -> new NotFoundException("Sekolah tidak ditemukan"));
    }
}
