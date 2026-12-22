package com.cms.model.enums;

public enum ConductRating {
    EXCELLENT("EXCELLENT"),
    VERY_GOOD("VERY GOOD"),
    GOOD("GOOD"),
    SATISFACTORY("SATISFACTORY");

    private final String displayText;

    ConductRating(String displayText) {
        this.displayText = displayText;
    }

    public String getDisplayText() {
        return displayText;
    }

    public static String normalizeDisplay(String raw) {
        if (raw == null || raw.isBlank()) {
            return GOOD.displayText;
        }
        String trimmed = raw.trim().toUpperCase().replace(' ', '_');
        for (ConductRating rating : values()) {
            if (rating.name().equals(trimmed) || rating.displayText.equalsIgnoreCase(raw.trim())) {
                return rating.displayText;
            }
        }
        return raw.trim().toUpperCase();
    }
}
