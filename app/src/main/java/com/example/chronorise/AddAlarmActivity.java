package com.example.chronorise;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.NumberPicker;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.ToggleButton;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

public class AddAlarmActivity extends AppCompatActivity {

    private NumberPicker npHour, npMinute, npSteps;
    private ToggleButton toggleAMPM;
    private Spinner spChallenge, spSound;
    private TextView etLabel;
    private Button btnSave;

    private ToggleButton dayM, dayT, dayW, dayTH, dayF, daySA, daySU;

    private DatabaseHelper db;
    private int userId;
    private String[] stepsArray = {"10", "20", "30", "40", "50"};

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_add_alarm);

        db = new DatabaseHelper(this);
        userId = getIntent().getIntExtra("userId", -1);

        // Bind UI
        npHour = findViewById(R.id.npHour);
        npMinute = findViewById(R.id.npMinute);
        npSteps = findViewById(R.id.npSteps);
        toggleAMPM = findViewById(R.id.toggleAMPM);
        spChallenge = findViewById(R.id.spChallenge);
        spSound = findViewById(R.id.spSound);
        etLabel = findViewById(R.id.etLabel);
        btnSave = findViewById(R.id.btnSave);

        dayM = findViewById(R.id.dayM);
        dayT = findViewById(R.id.dayT);
        dayW = findViewById(R.id.dayW);
        dayTH = findViewById(R.id.dayTH);
        dayF = findViewById(R.id.dayF);
        daySA = findViewById(R.id.daySA);
        daySU = findViewById(R.id.daySU);

        setupNumberPickers();
        setupStepsPicker();
        setupDayToggles();
        setupSpinners();

        // Overlay permission
        if (!Settings.canDrawOverlays(this)) {
            Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName()));
            startActivity(intent);
        }

        // Exact alarm permission
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
            if (!am.canScheduleExactAlarms()) {
                Intent intent = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM);
                startActivity(intent);
            }
        }

        btnSave.setOnClickListener(v -> saveAlarm());
    }

    private void setupNumberPickers() {
        npHour.setMinValue(1);
        npHour.setMaxValue(12);
        npHour.setValue(7);

        npMinute.setMinValue(0);
        npMinute.setMaxValue(59);
        npMinute.setValue(0);
        npMinute.setFormatter(i -> String.format("%02d", i));
    }

    private void setupStepsPicker() {
        npSteps.setMinValue(0);
        npSteps.setMaxValue(stepsArray.length - 1);
        npSteps.setValue(stepsArray.length - 1);
        npSteps.setDisplayedValues(stepsArray);
        npSteps.setWrapSelectorWheel(true);
    }

    private void setupDayToggles() {
        ToggleButton[] days = {dayM, dayT, dayW, dayTH, dayF, daySA, daySU};
        for (ToggleButton day : days) {
            day.setOnCheckedChangeListener((buttonView, isChecked) -> { /* UI handled by selectors */ });
        }
    }

    private void setupSpinners() {
        List<String> challenges = new ArrayList<>();
        challenges.add("Walk Steps");
        challenges.add("Math Problem");
        challenges.add("Shake Phone");
        SpinnerAdapterHelper.setupSpinner(this, spChallenge, challenges);

        List<String> sounds = new ArrayList<>();
        sounds.add("Default");
        sounds.add("Birds");
        sounds.add("Beep");
        SpinnerAdapterHelper.setupSpinner(this, spSound, sounds);
    }

    private boolean hasExactAlarmPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
            return am.canScheduleExactAlarms();
        }
        return true;
    }

    private void requestExactAlarmPermission() {
        new AlertDialog.Builder(this)
                .setTitle("Exact Alarm Permission Required")
                .setMessage("Please allow exact alarms in Settings to make sure your alarm rings on time.")
                .setPositiveButton("Open Settings", (dialog, which) -> {
                    Intent intent = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM);
                    startActivity(intent);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void saveAlarm() {
        if (!hasExactAlarmPermission()) {
            requestExactAlarmPermission();
            return;
        }

        int hour = npHour.getValue();
        int minute = npMinute.getValue();
        String ampm = toggleAMPM.isChecked() ? "PM" : "AM";
        String label = etLabel.getText().toString().trim();
        String challenge = spChallenge.getSelectedItem() != null ? spChallenge.getSelectedItem().toString() : "Walk Steps";
        int steps = Integer.parseInt(stepsArray[npSteps.getValue()]);

        // Repeat days
        StringBuilder repeatDays = new StringBuilder();
        if (dayM.isChecked()) repeatDays.append("M ");
        if (dayT.isChecked()) repeatDays.append("T ");
        if (dayW.isChecked()) repeatDays.append("W ");
        if (dayTH.isChecked()) repeatDays.append("Th ");
        if (dayF.isChecked()) repeatDays.append("F ");
        if (daySA.isChecked()) repeatDays.append("Sa ");
        if (daySU.isChecked()) repeatDays.append("Su ");

        boolean enabled = true;

        // Save to DB
        long alarmId = db.addAlarm(userId, String.format("%02d:%02d %s", hour, minute, ampm),
                label, challenge, steps, enabled);

        if (alarmId > 0) {
            scheduleAlarm((int) alarmId, hour, minute, ampm, label, steps);
            Toast.makeText(this, "Alarm added", Toast.LENGTH_SHORT).show();
            finish();
        } else {
            Toast.makeText(this, "Error creating alarm", Toast.LENGTH_SHORT).show();
        }
    }

    private void scheduleAlarm(int id, int hour, int minute, String ampm, String label, int requiredSteps) {
        AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);

        Intent intent = new Intent(this, AlarmReceiver.class);
        intent.putExtra("alarmId", id);
        intent.putExtra("label", label);
        intent.putExtra("requiredSteps", requiredSteps);

        PendingIntent pi = PendingIntent.getBroadcast(
                this, id, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        Calendar now = Calendar.getInstance();
        Calendar triggerTime = (Calendar) now.clone();

        int hr24 = hour;
        if (ampm.equals("PM") && hour != 12) hr24 += 12;
        if (ampm.equals("AM") && hour == 12) hr24 = 0;

        triggerTime.set(Calendar.HOUR_OF_DAY, hr24);
        triggerTime.set(Calendar.MINUTE, minute);
        triggerTime.set(Calendar.SECOND, 0);
        triggerTime.set(Calendar.MILLISECOND, 0);

        if (triggerTime.before(now)) {
            triggerTime.add(Calendar.DAY_OF_YEAR, 1);
        }

        am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerTime.getTimeInMillis(), pi);
    }
}

