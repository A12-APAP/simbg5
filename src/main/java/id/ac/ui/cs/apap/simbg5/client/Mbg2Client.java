package id.ac.ui.cs.apap.simbg5.client;

import id.ac.ui.cs.apap.simbg5.dto.SekolahResponse;
import java.util.List;
import java.util.Optional;

public interface Mbg2Client {

    List<SekolahResponse> listSekolah();

    Optional<SekolahResponse> findSekolah(String id);
}
