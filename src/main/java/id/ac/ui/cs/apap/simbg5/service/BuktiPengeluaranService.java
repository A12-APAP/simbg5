package id.ac.ui.cs.apap.simbg5.service;

import id.ac.ui.cs.apap.simbg5.dto.response.buktipengeluaran.BuktiPengeluaranResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.buktipengeluaran.BuktiPengeluaranResponseDTO.Download;
import id.ac.ui.cs.apap.simbg5.dto.response.buktipengeluaran.BuktiPengeluaranResponseDTO.ListResponse;
import id.ac.ui.cs.apap.simbg5.security.CurrentUser;
import java.io.InputStream;

public interface BuktiPengeluaranService {

    ListResponse list(CurrentUser user, String claimId, String itemId);

    Download download(CurrentUser user, String claimId, String itemId, String id);

    BuktiPengeluaranResponseDTO upload(
            CurrentUser user, String claimId, String itemId, String namaFile, InputStream file);
}
