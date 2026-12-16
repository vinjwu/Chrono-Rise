package com.example.chronorise;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.util.Log;
import android.widget.Toast;

public class AlarmReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null) return;
        Intent service = new Intent(context, StepDetectionService.class);
        service.putExtra("alarmId", intent.getIntExtra("alarmId", -1));
        service.putExtra("requiredSteps", Math.max(1,
                intent.getIntExtra("requiredSteps", 50)));
        service.putExtra("label", intent.getStringExtra("label"));
        // The service owns BOTH playback and step detection. Never start a
        // receiver-local ringtone: the service would have no handle to stop it.
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(service);
            } else {
                context.startService(service);
            }
        } catch (RuntimeException e) {
            Log.e("ChronoRise", "Unable to start alarm challenge", e);
            Toast.makeText(context, "Could not start alarm challenge: "
                    + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }
}
