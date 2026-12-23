package com.siit.recipeapp.data.local;

import androidx.room.TypeConverter;

import org.json.JSONArray;
import org.json.JSONException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public final class Converters {

    private Converters(){}

    @TypeConverter
    public static String fromLocalDate(LocalDate value){
        return value == null ? null : value.toString();
    }

    @TypeConverter
    public static LocalDate toLocalDate(String value){
        return value == null ? null : LocalDate.parse(value);
    }

    @TypeConverter
    public static String fromLocalDateTime(LocalDateTime value){
        return value == null ? null : value.toString();
    }

    @TypeConverter
    public static LocalDateTime toLocalDateTime(String value){
        return value == null ? null : LocalDateTime.parse(value);
    }

    @TypeConverter
    public static String fromStringList(List<String> value) {
        return value == null ? null : new JSONArray(value).toString();
    }

    @TypeConverter
    public static List<String> toStringList(String value) {
        if (value == null) {
            return null;
        }

        try {
            JSONArray json = new JSONArray(value);
            List<String> result = new ArrayList<>();

            for (int i = 0; i < json.length(); i++) {
                result.add(json.getString(i));
            }

            return result;
        } catch (JSONException e) {
            throw new IllegalArgumentException("Invalid string list.", e);
        }
    }
}
