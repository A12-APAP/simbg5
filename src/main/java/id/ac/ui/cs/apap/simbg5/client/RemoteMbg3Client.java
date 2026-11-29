package id.ac.ui.cs.apap.simbg5.client;

import id.ac.ui.cs.apap.simbg5.dto.BaseResponseDTO;
import id.ac.ui.cs.apap.simbg5.exception.ServiceUnavailableException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;

@Component
public class RemoteMbg3Client implements Mbg3Client {

    private static final String UNAVAILABLE = "Layanan pemetaan sekolah tidak tersedia";
    private static final ParameterizedTypeReference<BaseResponseDTO<List<SchoolAssignment>>> TYPE =
            new ParameterizedTypeReference<>() { };

    private final RemoteServiceCaller caller;

    public RemoteMbg3Client(RemoteServiceCaller caller) {
        this.caller = caller;
    }

    @Override
    public Set<String> listSchoolIds(String dapurId) {
        BaseResponseDTO<List<SchoolAssignment>> response;
        try {
            response = caller.call("mbg3", UNAVAILABLE, client -> client.get()
                    .uri("/api/internal/pemetaan-sekolah?dapurId={dapurId}", dapurId)
                    .retrieve().body(TYPE));
        } catch (RestClientException ex) {
            throw new ServiceUnavailableException(UNAVAILABLE, ex);
        }
        if (response == null || response.status() != 200 || response.data() == null) {
            throw new ServiceUnavailableException(UNAVAILABLE);
        }

        Set<String> schoolIds = new HashSet<>();
        for (SchoolAssignment assignment : response.data()) {
            if (assignment == null || !dapurId.equals(assignment.dapurId())
                    || assignment.sekolahId() == null || assignment.sekolahId().isBlank()) {
                throw new ServiceUnavailableException(UNAVAILABLE);
            }
            schoolIds.add(assignment.sekolahId());
        }
        return schoolIds;
    }

    private record SchoolAssignment(String sekolahId, String dapurId) {
    }
}
