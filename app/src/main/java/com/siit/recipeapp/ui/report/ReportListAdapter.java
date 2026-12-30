package com.siit.recipeapp.ui.report;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.report.ContentReport;

import java.util.Objects;
import java.util.function.Consumer;

// S2 Prikazuje prijave u zajednickom prikazu kartica
final class ReportListAdapter extends ListAdapter<ContentReport, ReportListAdapter.ReportHolder> {
    private final Consumer<ContentReport> openReport;

    ReportListAdapter(Consumer<ContentReport> openReport) {
        super(new DiffUtil.ItemCallback<ContentReport>() {
            @Override
            public boolean areItemsTheSame(@NonNull ContentReport oldReport, @NonNull ContentReport newReport) {
                return oldReport.id.equals(newReport.id);
            }

            @Override
            public boolean areContentsTheSame(@NonNull ContentReport oldReport, @NonNull ContentReport newReport) {
                return oldReport.status == newReport.status
                        && Objects.equals(oldReport.target.title, newReport.target.title)
                        && Objects.equals(oldReport.reason, newReport.reason)
                        && Objects.equals(oldReport.reporterName, newReport.reporterName)
                        && Objects.equals(oldReport.submittedAt, newReport.submittedAt);
            }
        });
        this.openReport = openReport;
        setStateRestorationPolicy(StateRestorationPolicy.PREVENT_WHEN_EMPTY);
    }

    @NonNull
    @Override
    public ReportHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View row = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_review_summary, parent, false);
        return new ReportHolder(row);
    }

    @Override
    public void onBindViewHolder(@NonNull ReportHolder holder, int position) {
        ContentReport report = getItem(position);
        ReportUi.bindSummary(holder.itemView, report, report.reason);
        holder.itemView.setOnClickListener(view -> openReport.accept(report));
    }

    static final class ReportHolder extends RecyclerView.ViewHolder {
        ReportHolder(View row) {
            super(row);
        }
    }
}
