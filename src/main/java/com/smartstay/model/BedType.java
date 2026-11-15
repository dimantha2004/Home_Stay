package com.smartstay.model;

/** Bed types listed in the brief. */
public enum BedType {
    SINGLE("Single"),
    DOUBLE("Double"),
    QUEEN("Queen"),
    KING("King");

    private final String label;

    BedType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    /** Shown in ComboBoxes and tables. */
    @Override
    public String toString() {
        return label;
    }
}
