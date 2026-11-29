package id.ac.ui.cs.apap.simbg5.security.scope;

import id.ac.ui.cs.apap.simbg5.client.Mbg3Client;
import id.ac.ui.cs.apap.simbg5.exception.ForbiddenException;
import id.ac.ui.cs.apap.simbg5.security.CurrentUser;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
public class SchoolScope {

    private final Mbg3Client mbg3;

    public SchoolScope(Mbg3Client mbg3) {
        this.mbg3 = mbg3;
    }

    public void requireSchool(CurrentUser user, String schoolId) {
        if (!getSchoolIds(user).contains(schoolId)) {
            throw new ForbiddenException("Sekolah di luar cakupan dapur pengguna");
        }
    }

    public Set<String> getSchoolIds(CurrentUser user) {
        String dapurId = user.dapurId();
        if (dapurId == null || dapurId.isBlank()) {
            throw new ForbiddenException("Token Kepala SPPG tidak memuat dapurId");
        }
        return mbg3.listSchoolIds(dapurId);
    }
}
