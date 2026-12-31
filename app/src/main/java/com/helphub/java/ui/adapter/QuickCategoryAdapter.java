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

import com.helphub.java.R;
import com.helphub.java.util.CategoryUtil;

public class QuickCategoryAdapter extends RecyclerView.Adapter<QuickCategoryAdapter.ViewHolder> {

    public interface OnCategoryClickListener {
        void onCategoryClick(String category);
    }

    private final String[] categories = new String[] {
            "HOSPITAL",
            "AMBULANCE",
            "POLICE",
            "FIRE_RESCUE",
            "VEHICLE_MECHANIC",
            "TOWING_SERVICE",
            "RESTAURANT",
            "REST_HOUSE"
    };

    private final OnCategoryClickListener listener;
    private boolean isBangla = false;

    public QuickCategoryAdapter(OnCategoryClickListener listener) {
        this.listener = listener;
    }

    public void setBangla(boolean bangla) {
        this.isBangla = bangla;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_quick_category, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        String cat = categories[position];
        int fgColor = CategoryUtil.getColor(cat);
        int bgColor = CategoryUtil.getBgColor(cat);

        holder.ivIcon.setImageResource(CategoryUtil.getIconRes(cat));
        holder.ivIcon.setColorFilter(fgColor);
        ViewCompat.setBackgroundTintList(holder.iconBg, ColorStateList.valueOf(bgColor));
        holder.tvLabel.setText(CategoryUtil.getDisplayName(cat, isBangla));

        holder.itemView.setOnClickListener(v -> {
            if (listener != null) {
                listener.onCategoryClick(cat);
            }
        });
    }

    @Override
    public int getItemCount() {
        return categories.length;
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final FrameLayout iconBg;
        final ImageView ivIcon;
        final TextView tvLabel;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            iconBg = itemView.findViewById(R.id.cat_icon_bg);
            ivIcon = itemView.findViewById(R.id.iv_cat_icon);
            tvLabel = itemView.findViewById(R.id.tv_cat_label);
        }
    }
}
