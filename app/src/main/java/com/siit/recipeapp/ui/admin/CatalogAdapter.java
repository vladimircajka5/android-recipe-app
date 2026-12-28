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
        extends ListAdapter<CatalogRow, CatalogAdapter.ViewHolder> {

    private final Consumer<CatalogRow> onClick;

    private static final DiffUtil.ItemCallback<CatalogRow> DIFF_CALLBACK = new DiffUtil.ItemCallback<CatalogRow>() {

                @Override
                public boolean areItemsTheSame(@NonNull CatalogRow oldItem, @NonNull CatalogRow newItem) {
                    return oldItem.type == newItem.type && oldItem.id.equals(newItem.id);
                }

                @Override
                public boolean areContentsTheSame(@NonNull CatalogRow oldItem, @NonNull CatalogRow newItem) {
                    return oldItem.name.equals(newItem.name)
                            && oldItem.description.equals(
                            newItem.description);
                }
            };

    public CatalogAdapter(Consumer<CatalogRow> onClick) {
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

        CatalogRow row = getItem(position);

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
