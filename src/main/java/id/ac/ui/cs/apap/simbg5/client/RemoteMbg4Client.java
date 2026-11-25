package id.ac.ui.cs.apap.simbg5.client;

import id.ac.ui.cs.apap.simbg5.dto.BaseResponseDTO;
import id.ac.ui.cs.apap.simbg5.exception.NotFoundException;
import id.ac.ui.cs.apap.simbg5.exception.ServiceUnavailableException;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;

@Component
public class RemoteMbg4Client implements Mbg4Client {

    private static final String PATH = "/api/internal/pesanan";
    private static final String UNAVAILABLE = "Layanan pengadaan tidak tersedia";
    private static final Set<String> ELIGIBLE = Set.of("SELESAI", "DITUTUP");
    private static final ParameterizedTypeReference<BaseResponseDTO<PurchaseOrder>> DETAIL =
            new ParameterizedTypeReference<>() { };
    private static final ParameterizedTypeReference<BaseResponseDTO<List<PurchaseOrder>>> LIST =
            new ParameterizedTypeReference<>() { };

    private final RemoteServiceCaller caller;

    public RemoteMbg4Client(RemoteServiceCaller caller) {
        this.caller = caller;
    }

    @Override
    public List<PurchaseOrder> listEligibleOrders(String dapurId, LocalDate from, LocalDate to) {
        try {
            return data(caller.call("mbg4", UNAVAILABLE, client -> client.get().uri(uri -> uri.path(PATH)
                    .queryParamIfPresent("dapurId", Optional.ofNullable(dapurId))
                    .queryParamIfPresent("tanggalAwal", Optional.ofNullable(from))
                    .queryParamIfPresent("tanggalAkhir", Optional.ofNullable(to))
                    .build()).retrieve().body(LIST))).stream().map(RemoteMbg4Client::eligible).toList();
        } catch (RestClientException ex) {
            throw new ServiceUnavailableException(UNAVAILABLE, ex);
        }
    }

    @Override
    public PurchaseOrder requireEligibleOrder(String id) {
        try {
            return eligible(data(caller.call("mbg4", UNAVAILABLE, client -> client.get()
                    .uri(PATH + "/{id}", id).retrieve().body(DETAIL))));
        } catch (HttpClientErrorException.NotFound ex) {
            throw new NotFoundException("Pesanan pengadaan yang dapat diklaim tidak ditemukan");
        } catch (RestClientException ex) {
            throw new ServiceUnavailableException(UNAVAILABLE, ex);
        }
    }

    private static PurchaseOrder eligible(PurchaseOrder order) {
        if (order.status() == null || !ELIGIBLE.contains(order.status())) {
            throw new ServiceUnavailableException(UNAVAILABLE);
        }
        return order;
    }

    private static <T> T data(BaseResponseDTO<T> response) {
        if (response == null || response.status() != 200 || response.data() == null) {
            throw new ServiceUnavailableException(UNAVAILABLE);
        }
        return response.data();
    }
}
