package com.helphub.java.ui.adapter;

import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.view.ViewCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.helphub.java.R;
import com.helphub.java.model.ServiceItem;
import com.helphub.java.util.CategoryUtil;
import com.helphub.java.util.DistanceUtil;
import com.helphub.java.util.IntentUtil;

import java.util.ArrayList;
import java.util.List;

public class ServiceAdapter extends RecyclerView.Adapter<ServiceAdapter.ViewHolder> {

    public interface OnServiceClickListener {
        void onServiceClick(ServiceItem item);
    }

    private final List<ServiceItem> items = new ArrayList<>();
    private final OnServiceClickListener listener;
    private boolean isBangla = false;

    public ServiceAdapter(OnServiceClickListener listener) {
        this.listener = listener;
    }

    public void setItems(List<ServiceItem> newItems, boolean bangla) {
        this.isBangla = bangla;
        items.clear();
        if (newItems != null) {
            items.addAll(newItems);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_service, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        ServiceItem item = items.get(position);
        int fgColor = CategoryUtil.getColor(item.category);
        int bgColor = CategoryUtil.getBgColor(item.category);

        holder.ivIcon.setImageResource(CategoryUtil.getIconRes(item.category));
        holder.ivIcon.setColorFilter(fgColor);
        ViewCompat.setBackgroundTintList(holder.iconBg, ColorStateList.valueOf(bgColor));

        holder.tvCategory.setText(CategoryUtil.getDisplayName(item.category, isBangla));
        holder.tvCategory.setTextColor(fgColor);
        holder.tvVerified.setVisibility(item.isVerified() ? View.VISIBLE : View.GONE);

        holder.tvName.setText(item.getName(isBangla));

        String address = "";
        if (item.areaName != null && !item.areaName.isEmpty()) {
            address = item.areaName;
        }
        if (item.addressLine != null && !item.addressLine.isEmpty()) {
            address = address.isEmpty() ? item.addressLine : address + " · " + item.addressLine;
        }
        holder.tvAddress.setText(address.isEmpty()
                ? (item.openingHoursText != null ? item.openingHoursText : "Bangladesh")
                : address);

        String dist = DistanceUtil.formatDistance(item.distanceKm);
        holder.tvDistance.setText(dist);
        holder.tvDistance.setVisibility(dist.isEmpty() ? View.GONE : View.VISIBLE);

        List<String> vCodes = item.getVehicleTypeCodes();
        if (!vCodes.isEmpty()) {
            StringBuilder vb = new StringBuilder();
            for (int i = 0; i < vCodes.size(); i++) {
                if (i > 0) vb.append(" · ");
                vb.append(CategoryUtil.getVehicleLabel(vCodes.get(i), isBangla));
            }
            holder.tvVehicles.setText(vb.toString());
            holder.tvVehicles.setVisibility(View.VISIBLE);
        } else {
            holder.tvVehicles.setVisibility(View.GONE);
        }

        String phone = item.getPrimaryPhone();
        holder.btnCall.setEnabled(phone != null && !phone.isEmpty());
        holder.btnCall.setText(phone != null && !phone.isEmpty()
                ? (isBangla ? "কল" : "Call")
                : (isBangla ? "নম্বর নেই" : "No Phone"));
        holder.btnCall.setOnClickListener(v -> IntentUtil.dialPhone(v.getContext(), phone));

        holder.btnDirections.setEnabled(item.hasCoordinates());
        holder.btnDirections.setText(isBangla ? "দিকনির্দেশনা" : "Directions");
        holder.btnDirections.setOnClickListener(v -> {
            if (item.hasCoordinates()) {
                IntentUtil.openDirections(v.getContext(), item.latitude, item.longitude, item.getName(isBangla));
            }
        });

        holder.itemView.setOnClickListener(v -> {
            if (listener != null) {
                listener.onServiceClick(item);
            }
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final FrameLayout iconBg;
        final ImageView ivIcon;
        final TextView tvCategory;
        final TextView tvVerified;
        final TextView tvDistance;
        final TextView tvName;
        final TextView tvAddress;
        final TextView tvVehicles;
        final MaterialButton btnCall;
        final MaterialButton btnDirections;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            iconBg = itemView.findViewById(R.id.icon_bg);
            ivIcon = itemView.findViewById(R.id.iv_category_icon);
            tvCategory = itemView.findViewById(R.id.tv_category_tag);
            tvVerified = itemView.findViewById(R.id.tv_verified_badge);
            tvDistance = itemView.findViewById(R.id.tv_distance);
            tvName = itemView.findViewById(R.id.tv_service_name);
            tvAddress = itemView.findViewById(R.id.tv_service_address);
            tvVehicles = itemView.findViewById(R.id.tv_vehicle_tags);
            btnCall = itemView.findViewById(R.id.btn_item_call);
            btnDirections = itemView.findViewById(R.id.btn_item_directions);
        }
    }
}
