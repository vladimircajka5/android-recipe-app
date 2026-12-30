package com.siit.recipeapp.ui.notifications;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Typeface;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.card.MaterialCardView;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.notification.AppNotification;
import com.siit.recipeapp.data.model.notification.NotificationType;

import java.text.DateFormat;
import java.util.Date;
import java.util.Objects;

public final class NotificationAdapter extends
        ListAdapter<AppNotification, NotificationAdapter.NotificationHolder> {

    public interface OnNotificationClickListener {
        void onNotificationClick(AppNotification notification);
    }

    private final OnNotificationClickListener listener;

    public NotificationAdapter(OnNotificationClickListener listener) {
        super(DIFF_CALLBACK);
        this.listener = listener;
    }

    private static final DiffUtil.ItemCallback<AppNotification>
            DIFF_CALLBACK = new DiffUtil.ItemCallback<AppNotification>() {

        @Override
        public boolean areItemsTheSame(
                @NonNull AppNotification oldItem,
                @NonNull AppNotification newItem) {

            return oldItem.getId().equals(newItem.getId())
                    && oldItem.getOwnerId().equals(newItem.getOwnerId());
        }

        @SuppressLint("DiffUtilEquals")
        @Override
        public boolean areContentsTheSame(
                @NonNull AppNotification oldItem,
                @NonNull AppNotification newItem) {

            return oldItem.getTitle().equals(newItem.getTitle())
                    && oldItem.getMessage().equals(newItem.getMessage())
                    && oldItem.getType() == newItem.getType()
                    && oldItem.getCreatedAt() == newItem.getCreatedAt()
                    && oldItem.isAdminOnly() == newItem.isAdminOnly()
                    && Objects.equals(
                    oldItem.getReadAt(),
                    newItem.getReadAt())
                    && Objects.equals(
                    oldItem.getReferenceId(),
                    newItem.getReferenceId());
        }
    };

    @NonNull
    @Override
    public NotificationHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {

        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_notification, parent, false);

        return new NotificationHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull NotificationHolder holder, int position) {

        AppNotification notification = getItem(position);

        Context context = holder.itemView.getContext();

        boolean read = notification.isRead();

        int primary = ContextCompat.getColor(context, R.color.app_primary);

        int secondary = ContextCompat.getColor(context, R.color.app_text_secondary);

        int outline = ContextCompat.getColor(context, R.color.app_outline);

        holder.title.setText(notification.getTitle());

        holder.title.setTypeface(
                null,
                read ? Typeface.NORMAL : Typeface.BOLD);

        holder.message.setText(notification.getMessage());

        holder.type.setText(
                context.getResources()
                        .getStringArray(R.array.notification_types)
                        [notification.getType().ordinal() + 1]);

        holder.icon.setImageResource(iconForType(notification.getType()));

        holder.icon.setImageTintList(
                android.content.res.ColorStateList.valueOf(
                        read ? secondary : primary));

        holder.state.setText(read
                ? R.string.notifications_read
                : R.string.notifications_unread);

        holder.state.setTextColor(read ? secondary : primary);

        holder.card.setStrokeColor(read ? outline : primary);

        holder.date.setText(
                DateFormat.getDateTimeInstance(
                                DateFormat.MEDIUM,
                                DateFormat.SHORT)
                        .format(new Date(notification.getCreatedAt())));

        holder.itemView.setOnClickListener(view -> listener.onNotificationClick(notification));
    }

    private int iconForType(NotificationType type) {

        switch (type) {

            case ACCOUNT:
                return R.drawable.ic_nav_profile;
            case EXPIRY:
                return R.drawable.ic_nav_pantry;
            case TIMER:
                return R.drawable.ic_timer;
            case REPORT:
            case CONTENT_REMOVAL:
                return R.drawable.ic_home_report;
            case CATEGORY_PROPOSAL:
                return R.drawable.ic_action_edit;
            case SHOPPING_REMINDER:
                return R.drawable.ic_nav_shopping;
            default:
                return R.drawable.ic_home_notifications;
        }
    }

    static final class NotificationHolder extends RecyclerView.ViewHolder {

        final MaterialCardView card;
        final ImageView icon;
        final TextView type;
        final TextView title;
        final TextView message;
        final TextView state;
        final TextView date;

        NotificationHolder(@NonNull View itemView) {

            super(itemView);

            card = (MaterialCardView) itemView;
            icon = itemView.findViewById(R.id.iv_notification_icon);
            type = itemView.findViewById(R.id.tv_notification_type);
            title = itemView.findViewById(R.id.tv_notification_title);
            message = itemView.findViewById(R.id.tv_notification_message);
            state = itemView.findViewById(R.id.tv_notification_state);
            date = itemView.findViewById(R.id.tv_notification_date);
        }
    }
}