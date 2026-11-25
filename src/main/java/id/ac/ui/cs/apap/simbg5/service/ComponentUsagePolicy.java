package id.ac.ui.cs.apap.simbg5.service;

/** Optional Claim integration. Runs inside the parent budget lock before a component update. */
public interface ComponentUsagePolicy {

    void validateUpdate(String componentId, long newAllocation, long newMaxRate);
}
