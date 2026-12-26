package com.siit.recipeapp.ui.profile;

import com.siit.recipeapp.data.model.location.Location;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

// S1 Priprema zastave drzava i tekst lokacije za prikaz.
public final class CountryFlag {

    // Constructor

    private CountryFlag() {
    }


    // ===== Drzave =====

    // Naziv drzave sa zastavom
    public static String format(String country) {

        if (country == null || country.trim().isEmpty()) return "";

        String name = country.trim();

        for (String code : Locale.getISOCountries()) {

            Locale locale = new Locale.Builder()
                    .setRegion(code)
                    .build();

            // Pronadji ISO oznaku drzave po njenom engleskom nazivu.
            if (name.equalsIgnoreCase(locale.getDisplayCountry(Locale.ENGLISH))) {
                return formatCountry(code, name);
            }
        }

        return name;
    }

    // Formiranje zastave iz dva regionalna Unicode simbola
    static String formatCountry(String code, String name) {
        int first = 0x1F1E6 + code.charAt(0) - 'A';
        int second = 0x1F1E6 + code.charAt(1) - 'A';
        String flag = new String(Character.toChars(first)) + new String(Character.toChars(second));
        return flag + " " + name;
    }


    // ===== Lokacija =====

    // Prikaz samo popunjenih delova lokacije
    static String formatLocation(Location location) {

        if (location == null) return "";

        List<String> parts = new ArrayList<>();
        String country = location.getCountry();
        String region = location.getRegion();
        String city = location.getCity();

        if (country != null && !country.isBlank()) parts.add(format(country));
        if (region != null && !region.isBlank()) parts.add(region.trim());
        if (city != null && !city.isBlank()) parts.add(city.trim());

        return String.join(", ", parts);
    }
}
