package id.ac.ui.cs.apap.simbg5.client;

import id.ac.ui.cs.apap.simbg5.dto.BaseResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.incident.IncidentResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.school.SchoolResponseDTO;
import id.ac.ui.cs.apap.simbg5.exception.ServiceUnavailableException;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;

@Component
public class RemoteMbg2Client implements Mbg2Client {

    private static final String SCHOOL_PATH = "/api/internal/sekolah";
    private static final String UNAVAILABLE = "Layanan sekolah tidak tersedia";
    private static final String INCIDENT_PATH = "/api/internal/insiden";
    private static final String INCIDENT_UNAVAILABLE = "Layanan laporan insiden tidak tersedia";
    private static final ParameterizedTypeReference<BaseResponseDTO<List<SchoolData>>> LIST_TYPE =
            new ParameterizedTypeReference<>() { };
    private static final ParameterizedTypeReference<BaseResponseDTO<SchoolData>> DETAIL_TYPE =
            new ParameterizedTypeReference<>() { };

    private static final String PENALTY_UNAVAILABLE = "Layanan denda insiden tidak tersedia";

    private final RemoteServiceCaller caller;
    private final String penaltyListPath;
    private final String penaltyDetailPath;

    public RemoteMbg2Client(RemoteServiceCaller caller,
            @Value("${simbg.mbg2.penalties.list-path:}") String penaltyListPath,
            @Value("${simbg.mbg2.penalties.detail-path:}") String penaltyDetailPath) {
        this.caller = caller;
        this.penaltyListPath = penaltyListPath;
        this.penaltyDetailPath = penaltyDetailPath;
    }

    @Override
    public List<SchoolResponseDTO> listSekolah() {
        try {
            var response = caller.call("mbg2", UNAVAILABLE,
                    client -> client.get().uri(SCHOOL_PATH).retrieve().body(LIST_TYPE));
            return requireData(response).stream().map(SchoolData::toResponse).toList();
        } catch (RestClientException ex) {
            throw new ServiceUnavailableException(UNAVAILABLE, ex);
        }
    }

    @Override
    public Optional<SchoolResponseDTO> findSekolah(String id) {
        try {
            var response = caller.call("mbg2", UNAVAILABLE,
                    client -> client.get().uri(SCHOOL_PATH + "/{id}", id).retrieve().body(DETAIL_TYPE));
            return Optional.of(requireData(response).toResponse());
        } catch (HttpClientErrorException.NotFound ex) {
            return Optional.empty();
        } catch (RestClientException ex) {
            throw new ServiceUnavailableException(UNAVAILABLE, ex);
        }
    }

    @Override
    public List<SchoolResponseDTO> listSchoolsForOperator(String operatorId) {
        try {
            var response = caller.call("mbg2", UNAVAILABLE, client -> client.get().uri(uri -> uri
                    .path(SCHOOL_PATH).queryParam("operatorSekolahId", "{operatorId}").build(operatorId))
                    .retrieve().body(LIST_TYPE));
            return requireData(response).stream().map(SchoolData::toResponse).toList();
        } catch (RestClientException ex) {
            throw new ServiceUnavailableException(UNAVAILABLE, ex);
        }
    }

    @Override
    public List<IncidentResponseDTO> listIncidents() {
        ParameterizedTypeReference<BaseResponseDTO<List<IncidentResponseDTO>>> type =
                new ParameterizedTypeReference<>() { };
        try {
            var response = caller.call("mbg2", INCIDENT_UNAVAILABLE,
                    client -> client.get().uri(INCIDENT_PATH).retrieve().body(type));
            return requireData(response, INCIDENT_UNAVAILABLE);
        } catch (RestClientException ex) {
            throw new ServiceUnavailableException(INCIDENT_UNAVAILABLE, ex);
        }
    }

    @Override
    public Optional<IncidentResponseDTO> findIncident(String id) {
        ParameterizedTypeReference<BaseResponseDTO<IncidentResponseDTO>> type =
                new ParameterizedTypeReference<>() { };
        try {
            var response = caller.call("mbg2", INCIDENT_UNAVAILABLE,
                    client -> client.get().uri(INCIDENT_PATH + "/{id}", id).retrieve().body(type));
            return Optional.of(requireData(response, INCIDENT_UNAVAILABLE));
        } catch (HttpClientErrorException.NotFound ex) {
            return Optional.empty();
        } catch (RestClientException ex) {
            throw new ServiceUnavailableException(INCIDENT_UNAVAILABLE, ex);
        }
    }

    @Override
    public List<ProposedPenaltyData> listPenalties() {
        if (!penaltyListPath.matches("/api/internal/[a-zA-Z0-9/_-]+")) {
            throw new ServiceUnavailableException(PENALTY_UNAVAILABLE);
        }
        ParameterizedTypeReference<BaseResponseDTO<List<ProposedPenaltyData>>> type =
                new ParameterizedTypeReference<>() { };
        try {
            var response = caller.call("mbg2", PENALTY_UNAVAILABLE,
                    client -> client.get().uri(penaltyListPath).retrieve().body(type));
            return requireData(response, PENALTY_UNAVAILABLE);
        } catch (RestClientException ex) {
            throw new ServiceUnavailableException(PENALTY_UNAVAILABLE, ex);
        }
    }

    @Override
    public Optional<ProposedPenaltyData> findPenalty(String id) {
        if (!penaltyDetailPath.endsWith("/{id}") || !penaltyDetailPath.replace("/{id}", "")
                .matches("/api/internal/[a-zA-Z0-9/_-]+")) {
            throw new ServiceUnavailableException(PENALTY_UNAVAILABLE);
        }
        ParameterizedTypeReference<BaseResponseDTO<ProposedPenaltyData>> type =
                new ParameterizedTypeReference<>() { };
        try {
            var response = caller.call("mbg2", PENALTY_UNAVAILABLE,
                    client -> client.get().uri(penaltyDetailPath, id).retrieve().body(type));
            return Optional.of(requireData(response, PENALTY_UNAVAILABLE));
        } catch (HttpClientErrorException.NotFound ex) {
            return Optional.empty();
        } catch (RestClientException ex) {
            throw new ServiceUnavailableException(PENALTY_UNAVAILABLE, ex);
        }
    }

    private static <T> T requireData(BaseResponseDTO<T> response) {
        return requireData(response, UNAVAILABLE);
    }

    private static <T> T requireData(BaseResponseDTO<T> response, String unavailableMessage) {
        if (response == null || response.status() != 200 || response.data() == null) {
            throw new ServiceUnavailableException(unavailableMessage);
        }
        return response.data();
    }

    private record SchoolData(String id, String namaSekolah, String jenjang, String provinsi, String kota,
                              String kecamatan, String desa, String jalan) {

        SchoolResponseDTO toResponse() {
            String address = Stream.of(jalan, desa, kecamatan, kota, provinsi)
                    .filter(part -> part != null && !part.isBlank()).collect(Collectors.joining(", "));
            return new SchoolResponseDTO(id, namaSekolah, jenjang, address);
        }
    }
}
