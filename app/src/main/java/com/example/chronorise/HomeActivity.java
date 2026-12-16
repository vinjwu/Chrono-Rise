package com.example.chronorise;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import android.widget.ImageButton;
import android.os.Build;
import android.widget.Toast;


import com.example.chronorise.adapters.AlarmAdapter;
import com.example.chronorise.models.Alarm;

import java.util.ArrayList;
import java.util.List;

public class HomeActivity extends AppCompatActivity {
    TextView tvWakeupSuccess, tvAvgTime, tvTotalSteps, tvStreak;
    RecyclerView rvAlarms;
    DatabaseHelper db;
    int userId;
    List<Alarm> alarms = new ArrayList<>();
    AlarmAdapter adapter;
    ImageButton btnAddAlarm;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_home);

        NotificationChannelHelper.createChannel(this);

        db = new DatabaseHelper(this);
        userId = getIntent().getIntExtra("userId", -1);

        tvWakeupSuccess = findViewById(R.id.tvWakeupSuccess);
        tvAvgTime = findViewById(R.id.tvAvgTime);
        tvTotalSteps = findViewById(R.id.tvTotalSteps);
        tvStreak = findViewById(R.id.tvStreak);
        btnAddAlarm = findViewById(R.id.btnAddAlarm);

        rvAlarms = findViewById(R.id.rvAlarms);
        rvAlarms.setLayoutManager(new LinearLayoutManager(this));

        adapter = new AlarmAdapter(this, alarms, new AlarmAdapter.Listener() {
            @Override
            public void onToggle(Alarm alarm, boolean enabled) {
                alarm.enabled = enabled;
                db.updateAlarm(alarm.id, enabled);
                if (enabled) scheduleAlarm(alarm); else cancelAlarm(alarm);
            }

            @Override
            public void onEdit(Alarm alarm) {
                startActivity(new Intent(HomeActivity.this, EditAlarmActivity.class).putExtra("alarmId", alarm.id));
            }

            @Override
            public void onDelete(Alarm alarm) {
                new AlertDialog.Builder(HomeActivity.this).setTitle("Delete").setMessage("Delete this alarm?")
                        .setPositiveButton("Yes", (d, w) -> { cancelAlarm(alarm); db.deleteAlarm(alarm.id); loadAlarms(); })
                        .setNegativeButton("No", null).show();
            }
        });

        rvAlarms.setAdapter(adapter);


        btnAddAlarm.setOnClickListener(v ->
                startActivity(new Intent(this, AddAlarmActivity.class)
                        .putExtra("userId", userId))
        );


        loadAlarms();
    }

    private void loadAlarms(){
        alarms.clear();
        alarms.addAll(db.getAlarms(userId));
        adapter.notifyDataSetChanged();
    }

    private void scheduleAlarm(Alarm alarm) {
        AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
            // Already requested in AddAlarmActivity
            Toast.makeText(this, "Please allow exact alarms in settings", Toast.LENGTH_SHORT).show();
            return;
        }

        Intent intent = new Intent(this, AlarmReceiver.class);
        intent.putExtra("alarmId", alarm.id);

        PendingIntent pi = PendingIntent.getBroadcast(
                this, alarm.id, intent, PendingIntent.FLAG_IMMUTABLE
        );

        long trigger = System.currentTimeMillis() + 10 * 1000; // for testing
        am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi);
    }


    private void cancelAlarm(Alarm alarm) {
        AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
        Intent intent = new Intent(this, AlarmReceiver.class);
        PendingIntent pi = PendingIntent.getBroadcast(this, alarm.id, intent, PendingIntent.FLAG_IMMUTABLE);
        am.cancel(pi);
    }




    @Override
    protected void onResume(){ super.onResume(); loadAlarms(); }
}
