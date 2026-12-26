package com.siit.recipeapp.data.model.ingredient;

import java.util.List;

public final class MeasurementUnit {
    public static final List<MeasurementUnit> STANDARD_UNITS = List.of(
            new MeasurementUnit("g", "Gram", "g"),
            new MeasurementUnit("kg", "Kilogram", "kg"),
            new MeasurementUnit("l", "Litre", "l"),
            new MeasurementUnit("ml", "Millilitre", "ml"),
            new MeasurementUnit("piece", "Piece", "pcs"));

    private final String id;
    private final String name;
    private final String abbreviation;

    public MeasurementUnit(String id, String name, String abbreviation) {
        this.id = id;
        this.name = name;
        this.abbreviation = abbreviation;
    }

    public String getId() { return id; }
    public String getName() { return name; }
    public String getAbbreviation() { return abbreviation; }
    @Override public String toString() { return name + " (" + abbreviation + ")"; }
}
