package id.ac.ui.cs.apap.simbg5.client;

import java.util.Optional;

/** Read-only lookup seam. A provider adapter can be registered after C08 is agreed. */
public interface MaterialCatalog {

    Optional<Material> findById(String id);

    record Material(String name, boolean active) {
    }
}
