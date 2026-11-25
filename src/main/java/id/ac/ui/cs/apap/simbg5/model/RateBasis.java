package id.ac.ui.cs.apap.simbg5.model;

import com.fasterxml.jackson.annotation.JsonCreator;

public enum RateBasis {
    PER_PORSI,
    PER_HARI,
    TOTAL;

    @JsonCreator
    public static RateBasis fromJson(String value) {
        return valueOf(value);
    }
}
