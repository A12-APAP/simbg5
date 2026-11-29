package id.ac.ui.cs.apap.simbg5.client;

import id.ac.ui.cs.apap.simbg5.dto.BaseResponseDTO;
import id.ac.ui.cs.apap.simbg5.exception.ServiceUnavailableException;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;

@Component
public class RemoteMbg1MaterialCatalog implements MaterialCatalog {

    private static final String UNAVAILABLE = "Katalog bahan baku tidak tersedia";
    private static final String ACTIVE = "Tersedia";
    private static final String INACTIVE = "Nonaktif";
    private static final ParameterizedTypeReference<BaseResponseDTO<List<Ingredient>>> TYPE =
            new ParameterizedTypeReference<>() { };

    private final RemoteServiceCaller caller;

    public RemoteMbg1MaterialCatalog(RemoteServiceCaller caller) {
        this.caller = caller;
    }

    @Override
    public Optional<Material> findById(String id) {
        return getCatalog().stream()
                .filter(ingredient -> ingredient.id().equals(id))
                .map(ingredient -> new Material(ingredient.nama(), ACTIVE.equals(ingredient.status())))
                .findFirst();
    }

    @Override
    public List<MaterialOption> listActiveMaterials() {
        return getCatalog().stream()
                .filter(ingredient -> ACTIVE.equals(ingredient.status()))
                .map(ingredient -> new MaterialOption(
                        ingredient.id(), ingredient.nama(), ingredient.satuan(), ingredient.dapurId()))
                .toList();
    }

    private List<Ingredient> getCatalog() {
        BaseResponseDTO<List<Ingredient>> response;
        try {
            response = caller.call("mbg1", UNAVAILABLE, client -> client.get()
                    .uri("/api/internal/bahan-baku").retrieve().body(TYPE));
        } catch (RestClientException ex) {
            throw new ServiceUnavailableException(UNAVAILABLE, ex);
        }
        if (response == null || response.status() != 200 || response.data() == null) {
            throw new ServiceUnavailableException(UNAVAILABLE);
        }

        Set<String> ids = new HashSet<>();
        for (Ingredient ingredient : response.data()) {
            if (ingredient == null || missing(ingredient.id()) || missing(ingredient.nama())
                    || missing(ingredient.satuan()) || missing(ingredient.dapurId())
                    || !ACTIVE.equals(ingredient.status()) && !INACTIVE.equals(ingredient.status())
                    || !ids.add(ingredient.id())) {
                throw new ServiceUnavailableException(UNAVAILABLE);
            }
        }
        return response.data();
    }

    private static boolean missing(String value) {
        return value == null || value.isBlank();
    }

    private record Ingredient(String id, String nama, String satuan, String status, String dapurId) {
    }
}
