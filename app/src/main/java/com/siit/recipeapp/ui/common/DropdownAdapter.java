package com.siit.recipeapp.ui.common;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.siit.recipeapp.R;

import java.util.List;

// S1 Zajednicki prikaz opcija u spinnerima i pretrazivim dropdown listama.
public class DropdownAdapter<T> extends ArrayAdapter<T> {

    // Svojstva
    private final boolean autocomplete;


    // Constructor
    public DropdownAdapter(Context context, List<T> values) {
        this(context, values, false);
    }

    public DropdownAdapter(Context context, List<T> values, boolean autocomplete) {
        super(context, autocomplete ? R.layout.item_dropdown : R.layout.item_spinner_selected, values);
        this.autocomplete = autocomplete;
        setDropDownViewResource(R.layout.item_dropdown);
    }


    // ===== Prikaz opcija =====

    // Prikaz izabrane stavke ili stavke pretrazive liste
    @NonNull
    @Override
    public View getView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
        View view = super.getView(position, convertView, parent);

        if (autocomplete) colorRow(view, position);

        return view;
    }

    // Prikaz stavke otvorene padajuce liste
    @Override
    public View getDropDownView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
        View view = super.getDropDownView(position, convertView, parent);
        colorRow(view, position);
        return view;
    }

    // Naizmenicno bojenje redova liste
    private void colorRow(View view, int position) {
        int color = position % 2 == 0 ? R.color.app_surface : R.color.app_background;
        view.setBackgroundColor(getContext().getColor(color));
    }
}
