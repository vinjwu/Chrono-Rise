package com.example.chronorise.adapters;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.example.chronorise.R;
import com.example.chronorise.models.Alarm;
import java.util.List;
import androidx.appcompat.widget.SwitchCompat;

public class AlarmAdapter extends RecyclerView.Adapter<AlarmAdapter.VH> {
    public interface Listener {
        void onToggle(Alarm alarm, boolean enabled);
        void onEdit(Alarm alarm);
        void onDelete(Alarm alarm);
    }

    private Context ctx;
    private List<Alarm> data;
    private Listener listener;

    public AlarmAdapter(Context ctx, List<Alarm> data, Listener listener){
        this.ctx = ctx; this.data = data; this.listener = listener;
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(ctx).inflate(R.layout.item_alarm, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH holder, int position) {
        Alarm a = data.get(position);

        // Bind text fields
        holder.tvTime.setText(a.time != null ? a.time : "");
        holder.tvLabel.setText(a.label != null ? a.label : "");
        holder.tvDays.setText(a.days != null ? a.days : "");

        // Remove previous listener before recycling
        holder.switchToggle.setOnCheckedChangeListener(null);

        // Set switch state
        holder.switchToggle.setChecked(a.enabled);

        // Set new listener
        holder.switchToggle.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (listener != null) listener.onToggle(a, isChecked);
        });

        // Edit and delete buttons
        holder.itemView.setOnClickListener(v -> {
            if (listener != null) listener.onEdit(a);
        });
        holder.btnDelete.setOnClickListener(v -> {
            if (listener != null) listener.onDelete(a);
        });
    }


    @Override
    public int getItemCount() { return data.size(); }

    static class VH extends RecyclerView.ViewHolder {
        TextView tvTime, tvLabel, tvDays, btnDelete;
        SwitchCompat switchToggle;

        VH(View itemView){
            super(itemView);
            tvTime = itemView.findViewById(R.id.tvTime);
            tvLabel = itemView.findViewById(R.id.tvLabel);
            tvDays = itemView.findViewById(R.id.tvDays); // THIS WAS MISSING
            switchToggle = itemView.findViewById(R.id.switchToggle);
            btnDelete = itemView.findViewById(R.id.btnDelete);
        }
    }

}

