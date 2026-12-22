package com.siit.recipeapp.ui.admin;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.siit.recipeapp.R;

import java.util.function.Consumer;

public final class CatalogAdapter
        extends ListAdapter<CatalogAdapter.Row, CatalogAdapter.ViewHolder> {

    private final Consumer<Row> onClick;

    public static final class Row {
        final int type;
        final String id;
        final String name;
        final String description;

        public Row(int type, String id, String name, String description) {

            this.type = type;
            this.id = id;
            this.name = name;
            this.description = description == null ? "" : description.trim();
        }
    }

    private static final DiffUtil.ItemCallback<Row> DIFF_CALLBACK = new DiffUtil.ItemCallback<Row>() {

                @Override
                public boolean areItemsTheSame(@NonNull Row oldItem, @NonNull Row newItem) {
                    return oldItem.type == newItem.type && oldItem.id.equals(newItem.id);
                }

                @Override
                public boolean areContentsTheSame(@NonNull Row oldItem, @NonNull Row newItem) {
                    return oldItem.name.equals(newItem.name)
                            && oldItem.description.equals(
                            newItem.description);
                }
            };

    public CatalogAdapter(Consumer<Row> onClick) {
        super(DIFF_CALLBACK);
        this.onClick = onClick;

        setStateRestorationPolicy(StateRestorationPolicy.PREVENT_WHEN_EMPTY);
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_catalog_entry, parent, false);

        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {

        Row row = getItem(position);

        holder.name.setText(row.name);

        boolean hasDescription = !row.description.isEmpty();

        holder.description.setText(row.description);

        holder.description.setVisibility(hasDescription ? View.VISIBLE : View.GONE);

        holder.itemView.setOnClickListener(v -> {
            int currentPosition = holder.getBindingAdapterPosition();

            if (currentPosition != RecyclerView.NO_POSITION) {
                onClick.accept(getItem(currentPosition));
            }
        });
    }

    static final class ViewHolder extends RecyclerView.ViewHolder {
        final TextView name;
        final TextView description;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            name = itemView.findViewById(R.id.tv_catalog_entry_name);
            description = itemView.findViewById(R.id.tv_catalog_entry_description);
        }
    }
}