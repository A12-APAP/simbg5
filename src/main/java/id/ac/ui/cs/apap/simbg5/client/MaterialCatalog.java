package id.ac.ui.cs.apap.simbg5.client;

import java.util.List;
import java.util.Optional;

/** Read-only access to the MBG1 ingredient catalog. */
public interface MaterialCatalog {

    Optional<Material> findById(String id);

    List<MaterialOption> listActiveMaterials();

    record MaterialOption(String id, String name, String unit, String kitchenId) {
    }

    record Material(String name, boolean active) {
    }
}
