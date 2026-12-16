package com.example.chronorise;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.IBinder;
import android.media.AudioAttributes;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.net.Uri;
import android.util.Log;
import android.provider.Settings;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

import java.util.ArrayDeque;
import java.util.Deque;

public class StepDetectionService extends Service
        implements SensorEventListener {

    private SensorManager sm;
    private Sensor acc;
    private Sensor gyro;

    private int steps = 0;
    private int requiredSteps = 50;
    private int alarmId = -1;

    /*
     * Step detection parameters
     *
     * These should be tuned using actual testing data.
     */
    private static final int FILTER_SIZE = 3;
    // Hysteresis: a complete low -> high -> release cycle is one candidate.
    private static final float VALLEY_THRESHOLD = 9.65f;
    private static final float RELEASE_THRESHOLD = 9.85f;
    private static final long MIN_PULSE_DURATION_MS = 60;
    private static final long MAX_PULSE_DURATION_MS = 1000;
    private static final long MAX_CYCLE_DURATION_MS = 1800;
    private static final int WAIT_FOR_VALLEY = 0, WAIT_FOR_PEAK = 1, WAIT_FOR_RELEASE = 2;
    private int cyclePhase = WAIT_FOR_VALLEY;
    private long peakCrossingTime = 0;
    private boolean cycleRotationRejected = false;

    // Minimum acceleration magnitude required to consider movement.
    private static final float ACCELERATION_THRESHOLD = 10.35f;

    // Minimum difference between peak and valley.
    private static final float MIN_STEP_AMPLITUDE = 0.90f;

    // Prevents two detections from being counted as separate steps.
    private static final long MIN_STEP_INTERVAL_MS = 220;

    // Maximum realistic interval allowed between walking steps.
    private static final long MAX_STEP_INTERVAL_MS = 2400;

    // Gyroscope threshold used to identify strong rotational movement.
    private static final float GYRO_THRESHOLD = 2.8f;

    // Sensor timestamps are monotonic nanoseconds, converted to milliseconds.
    private long lastCandidateTime = 0;
    private int pendingSteps = 0;
    private boolean walkingConfirmed = false;
    private static final int CONFIRMATION_STEPS = 3;
    private static final long GYRO_FRESHNESS_MS = 250;
    private static final long MOTION_WINDOW_MS = 400;
    private static final float MIN_VERTICAL_RMS = 0.10f;
    // Energy ratio 16 means horizontal RMS must exceed vertical RMS by 4x.
    // The previous ratio of 4 rejected normal handheld lateral movement.
    private static final float MAX_HORIZONTAL_VERTICAL_RATIO = 16.0f;
    private final Deque<MotionSample> motionWindow = new ArrayDeque<>();
    private final Deque<MotionSample> rotationWindow = new ArrayDeque<>();
    private float gravityX, gravityY, gravityZ;
    private boolean gravityInitialized = false;
    private long gravityStartTime = 0;
    private long gravitySampleTime = 0;
    private float verticalEnergy = 0f, horizontalEnergy = 0f;
    private float rotationRms = 0f;
    private Ringtone alarmRingtone;
    private static final class MotionSample {
        final long time;
        final float a, b;
        MotionSample(long time, float a, float b) {
            this.time = time; this.a = a; this.b = b;
        }
    }
    private boolean gyroAvailable = false;

    /*
     * Moving-average filter.
     */
    private final Deque<Float> accelerationBuffer = new ArrayDeque<>();


    private float currentValley = 0f;
    private long previousSampleTime = 0;
    private long valleyTime = 0;
    private float lastPeak = 0f;
    private float lastAmplitude = 0f;
    private float latestFiltered = 0f;
    private String detectionStatus = "Waiting for movement";
    private boolean completed = false;
    private boolean sensorsRegistered = false;

    /*
     * Gyroscope information.
     */
    private float gyroMagnitude = 0f;
    private long lastGyroTime = 0;

    /*
     * Used to avoid counting isolated movements.
     */


    private static final int NOTIF_ID = 9000;
    private static final String CHANNEL_ID = "chronorise_step_challenge_v2";

    private WindowManager windowManager;
    private View overlayView;
    private TextView tvSteps;
    private TextView tvTitle;

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {

        // A process restart without alarm extras must not start a phantom alarm.
        if (intent == null) {
            stopSelf();
            return START_NOT_STICKY;
        }
        int incomingAlarmId = intent.getIntExtra("alarmId", -1);
        if (incomingAlarmId != alarmId || completed) {
            steps = 0;
            completed = false;
            resetWalkingSequence();
            resetMotionFilters();
        }
        if (intent != null) {
            alarmId = incomingAlarmId;
            requiredSteps = Math.max(1, intent.getIntExtra("requiredSteps", 50));
        }

        sm = (SensorManager) getSystemService(
                Context.SENSOR_SERVICE
        );

        if (sm != null && !sensorsRegistered) {

            /*
             * Accelerometer
             */
            acc = sm.getDefaultSensor(
                    Sensor.TYPE_ACCELEROMETER
            );

            if (acc != null) {
                sensorsRegistered = sm.registerListener(
                        this, acc, SensorManager.SENSOR_DELAY_GAME);
                if (!sensorsRegistered) detectionStatus = "Accelerometer registration failed";
            }

            if (acc == null) detectionStatus = "No accelerometer available";

            /*
             * Optional gyroscope: never required to count steps.
             */
            gyro = sm.getDefaultSensor(
                    Sensor.TYPE_GYROSCOPE
            );

            if (gyro != null) {
                gyroAvailable = sm.registerListener(
                        this, gyro, SensorManager.SENSOR_DELAY_GAME);
            }
        }

        /*
         * Start foreground notification.
         */
        NotificationCompat.Builder nb =
                new NotificationCompat.Builder(
                        this,
                        CHANNEL_ID
                )
                        .setSmallIcon(
                                android.R.drawable.ic_lock_idle_alarm
                        )
                        .setContentTitle(
                                "ChronoRise - Step Challenge"
                        )
                        .setContentText(
                                "Walk to complete the challenge"
                        )
                        .setPriority(
                                NotificationCompat.PRIORITY_LOW
                        );

        startForeground(
                NOTIF_ID,
                nb.build()
        );

        startAlarmSound();
        updateOverlay();

        /*
         * Show overlay if permission is available.
         */
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
                && Settings.canDrawOverlays(this)) {

            showOverlay();
        }

        return START_NOT_STICKY;
    }

    private void createNotificationChannel() {

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {

            NotificationChannel channel =
                    new NotificationChannel(
                            CHANNEL_ID,
                            "ChronoRise",
                            NotificationManager.IMPORTANCE_LOW
                    );

            channel.setDescription("Step challenge progress; alarm audio is service controlled");
            channel.setSound(null, null);
            channel.enableVibration(false);

            NotificationManager nm =
                    getSystemService(
                            NotificationManager.class
                    );

            if (nm != null) {
                nm.createNotificationChannel(channel);
            }
        }
    }

    private void showOverlay() {

        if (overlayView != null) return;

        windowManager =
                (WindowManager) getSystemService(
                        WINDOW_SERVICE
                );

        overlayView =
                LayoutInflater.from(this)
                        .inflate(
                                R.layout.overlay_steps,
                                null
                        );

        tvSteps =
                overlayView.findViewById(
                        R.id.tvStepCount
                );

        tvTitle =
                overlayView.findViewById(
                        R.id.tvChallengeTitle
                );

        TextView instruction = overlayView.findViewById(R.id.tvInstruction);
        if (instruction != null) instruction.setText("Keep walking to stop the alarm");
        updateOverlay();

        WindowManager.LayoutParams params;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {

            params =
                    new WindowManager.LayoutParams(
                            WindowManager.LayoutParams.WRAP_CONTENT,
                            WindowManager.LayoutParams.WRAP_CONTENT,
                            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                                    | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                                    | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                            android.graphics.PixelFormat.TRANSLUCENT
                    );

        } else {

            params =
                    new WindowManager.LayoutParams(
                            WindowManager.LayoutParams.WRAP_CONTENT,
                            WindowManager.LayoutParams.WRAP_CONTENT,
                            WindowManager.LayoutParams.TYPE_PHONE,
                            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                                    | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                                    | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                            android.graphics.PixelFormat.TRANSLUCENT
                    );
        }

        params.gravity = Gravity.CENTER;

        windowManager.addView(
                overlayView,
                params
        );
    }

    private void updateOverlay() {

        if (tvSteps != null) {
            tvSteps.setText(
                    String.valueOf(steps)
            );
        }

        if (tvTitle != null) {
            tvTitle.setText(
                    "Walk " + requiredSteps + " Steps"
            );
        }
    }

    @Override
    public void onSensorChanged(SensorEvent event) {

        /*
         * -----------------------------
         * GYROSCOPE
         * -----------------------------
         */
        if (event.sensor.getType()
                == Sensor.TYPE_GYROSCOPE) {

            float gx = event.values[0];
            float gy = event.values[1];
            float gz = event.values[2];

            gyroMagnitude =
                    (float) Math.sqrt(
                            gx * gx
                                    + gy * gy
                                    + gz * gz
                    );

            lastGyroTime = event.timestamp / 1_000_000L;
            rotationWindow.addLast(new MotionSample(lastGyroTime,
                    gyroMagnitude * gyroMagnitude, 0f));
            while (!rotationWindow.isEmpty()
                    && lastGyroTime - rotationWindow.peekFirst().time > MOTION_WINDOW_MS) {
                rotationWindow.removeFirst();
            }
            float sum = 0f;
            for (MotionSample value : rotationWindow) sum += value.a;
            rotationRms = (float) Math.sqrt(sum / rotationWindow.size());
            return;
        }

        /*
         * -----------------------------
         * ACCELEROMETER
         * -----------------------------
         */
        if (event.sensor.getType()
                != Sensor.TYPE_ACCELEROMETER) {
            return;
        }

        long sampleTime = event.timestamp / 1_000_000L;
        if (completed) return;
        // A sensor delivery gap must not join two unrelated movements.
        if (previousSampleTime != 0 && sampleTime - previousSampleTime > 500) {
            resetWalkingSequence();
            resetMotionFilters();
        }
        previousSampleTime = sampleTime;

        float x = event.values[0];
        float y = event.values[1];
        float z = event.values[2];
        updateMotionEvidence(x, y, z, sampleTime);
        if (sampleTime - gravityStartTime < 800) {
            detectionStatus = "Settling sensors - hold the phone still briefly";
            return;
        }

        /*
         * Calculate acceleration magnitude.
         */
        float magnitude =
                (float) Math.sqrt(
                        x * x
                                + y * y
                                + z * z
                );

        /*
         * Add to moving-average buffer.
         */
        accelerationBuffer.addLast(
                magnitude
        );

        if (accelerationBuffer.size()
                > FILTER_SIZE) {

            accelerationBuffer.removeFirst();
        }

        /*
         * Don't detect until the filter
         * contains enough samples.
         */
        if (accelerationBuffer.size()
                < FILTER_SIZE) {
            return;
        }

        /*
         * Moving average.
         */
        float filteredAcceleration = 0f;

        for (float value :
                accelerationBuffer) {

            filteredAcceleration += value;
        }

        filteredAcceleration /=
                FILTER_SIZE;

        latestFiltered = filteredAcceleration;
        processMotionCycle(filteredAcceleration, sampleTime);
        if (lastCandidateTime != 0
                && sampleTime - lastCandidateTime > MAX_STEP_INTERVAL_MS) {
            resetWalkingSequence();
            detectionStatus = "Paused - waiting for steps";
        }

    }

    private void resetCycle() {
        cyclePhase = WAIT_FOR_VALLEY;
        peakCrossingTime = 0;
        cycleRotationRejected = false;
    }

    private void processMotionCycle(float value, long now) {
        if (cyclePhase != WAIT_FOR_VALLEY
                && now - valleyTime > MAX_CYCLE_DURATION_MS) {
            resetCycle();
        }
        if (cyclePhase == WAIT_FOR_VALLEY) {
            if (value <= VALLEY_THRESHOLD) {
                currentValley = value;
                valleyTime = now;
                cyclePhase = WAIT_FOR_PEAK;
                cycleRotationRejected = false;
            }
            return;
        }

        long gyroAge = now - lastGyroTime;
        if (gyroAvailable && lastGyroTime != 0 && gyroAge >= 0
                && gyroAge <= GYRO_FRESHNESS_MS && rotationRms > GYRO_THRESHOLD) {
            cycleRotationRejected = true;
        }
        if (cyclePhase == WAIT_FOR_PEAK) {
            if (value < currentValley) {
                currentValley = value;
                valleyTime = now;
            }
            if (value >= ACCELERATION_THRESHOLD) {
                peakCrossingTime = now;
                lastPeak = value;
                cyclePhase = WAIT_FOR_RELEASE;
            }
            return;
        }

        lastPeak = Math.max(lastPeak, value);
        long pulseDuration = now - peakCrossingTime;
        if (pulseDuration > MAX_PULSE_DURATION_MS) {
            detectionStatus = "Movement lasted too long";
            resetCycle();
            return;
        }
        // A local wiggle near the peak cannot count. The signal must fall
        // through the separate release threshold before it can be counted.
        if (value > RELEASE_THRESHOLD) return;
        lastAmplitude = lastPeak - currentValley;
        boolean insufficientVerticalMotion = verticalEnergy < MIN_VERTICAL_RMS * MIN_VERTICAL_RMS
                || horizontalEnergy > verticalEnergy * MAX_HORIZONTAL_VERTICAL_RATIO;
        boolean accepted = pulseDuration >= MIN_PULSE_DURATION_MS
                && lastAmplitude >= MIN_STEP_AMPLITUDE
                && !cycleRotationRejected && !insufficientVerticalMotion;
        resetCycle();
        if (accepted) {
            validateStep(now);
        } else {
            if (!walkingConfirmed) resetWalkingSequence();
            detectionStatus = "Incomplete or non-walking movement rejected";
        }
    }

    private void resetWalkingSequence() {
        lastCandidateTime = 0;
        pendingSteps = 0;
        walkingConfirmed = false;
    }

    /**
     * Threshold-based detection using accelerometer magnitude (m/s^2),
     * peak-to-valley amplitude, complete hysteresis cycles, and a 220-2400 ms interval. No hardware step
     * counter or ML model. Three consecutive candidates confirm movement; all are credited.
     * Thresholds are starting values, not measured accuracy claims. Repetitive
     * shaking can still resemble walking; test the intended phone placement.
     */
    private void validateStep(long now) {
        if (lastCandidateTime == 0) {
            lastCandidateTime = now;
            pendingSteps = 1;
            detectionStatus = "Candidate 1/3 - keep walking";
            return;
        }
        long interval = now - lastCandidateTime;
        if (interval < MIN_STEP_INTERVAL_MS) {
            detectionStatus = "Too soon - duplicate peak rejected";
            return;
        }

        // Changing from fast to slow walking is allowed; only the absolute
        // interval window matters. A pause starts a new confirmation sequence.
        if (interval > MAX_STEP_INTERVAL_MS) {
            resetWalkingSequence();
            lastCandidateTime = now;
            pendingSteps = 1;
            detectionStatus = "Candidate 1/3 - keep walking";
            return;
        }

        lastCandidateTime = now;
        if (!walkingConfirmed) {
            pendingSteps++;
            if (pendingSteps < CONFIRMATION_STEPS) {
                detectionStatus = "Candidate " + pendingSteps + "/3 - keep walking";
                return;
            }
            walkingConfirmed = true;
            steps += pendingSteps;
            pendingSteps = 0;
        } else {
            steps++;
        }
        detectionStatus = "Thresholds passed - step accepted";
        steps = Math.min(steps, requiredSteps);
        updateOverlay();
        if (steps >= requiredSteps) {
            completeChallenge();
        }
    }

    private void resetMotionFilters() {
        accelerationBuffer.clear();
        motionWindow.clear();
        rotationWindow.clear();
        resetCycle();
        gravityInitialized = false;
        gravitySampleTime = 0;
        previousSampleTime = 0;
        lastGyroTime = 0;
        rotationRms = 0f;
        lastPeak = lastAmplitude = latestFiltered = 0f;
    }

    private void updateMotionEvidence(float x, float y, float z, long now) {
        if (!gravityInitialized) {
            gravityX = x; gravityY = y; gravityZ = z;
            gravityInitialized = true;
            gravityStartTime = now;
            gravitySampleTime = now;
        }
        float dt = Math.max(0.001f, (now - gravitySampleTime) / 1000f);
        float alpha = 0.8f / (0.8f + dt);
        gravityX = alpha * gravityX + (1 - alpha) * x;
        gravityY = alpha * gravityY + (1 - alpha) * y;
        gravityZ = alpha * gravityZ + (1 - alpha) * z;
        gravitySampleTime = now;
        float g = (float) Math.sqrt(gravityX * gravityX
                + gravityY * gravityY + gravityZ * gravityZ);
        if (g < 1f) return;
        float lx = x - gravityX, ly = y - gravityY, lz = z - gravityZ;
        float vertical = (lx * gravityX + ly * gravityY + lz * gravityZ) / g;
        float horizontalSquared = Math.max(0f,
                lx * lx + ly * ly + lz * lz - vertical * vertical);
        motionWindow.addLast(new MotionSample(now, vertical * vertical, horizontalSquared));
        while (!motionWindow.isEmpty()
                && now - motionWindow.peekFirst().time > MOTION_WINDOW_MS) {
            motionWindow.removeFirst();
        }
        verticalEnergy = horizontalEnergy = 0f;
        for (MotionSample value : motionWindow) {
            verticalEnergy += value.a;
            horizontalEnergy += value.b;
        }
        verticalEnergy /= motionWindow.size();
        horizontalEnergy /= motionWindow.size();
    }

    private void startAlarmSound() {
        if (alarmRingtone != null && alarmRingtone.isPlaying()) return;
        try {
            Uri uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
            if (uri == null) uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
            alarmRingtone = RingtoneManager.getRingtone(this, uri);
            if (alarmRingtone == null) {
                detectionStatus = "Alarm sound unavailable - check sound settings";
                return;
            }
            alarmRingtone.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) alarmRingtone.setLooping(true);
            alarmRingtone.play();
        } catch (RuntimeException e) {
            Log.e("ChronoRise", "Unable to play alarm", e);
            detectionStatus = "Unable to play alarm - check sound settings";
        }
    }

    private void stopAlarmSound() {
        if (alarmRingtone != null) {
            alarmRingtone.stop();
            alarmRingtone = null;
        }
    }

    private void completeChallenge() {
        if (completed) return;
        completed = true;
        stopAlarmSound();
        if (sm != null) sm.unregisterListener(this);
        sensorsRegistered = false;
        gyroAvailable = false;
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null && alarmId >= 0) nm.cancel(alarmId);
        removeOverlay();
        stopForeground(true);
        stopSelf();
    }

    private void removeOverlay() {

        if (windowManager != null
                && overlayView != null) {

            try {
                windowManager.removeView(
                        overlayView
                );
            } catch (Exception ignored) {
            }

            overlayView = null;
        }
    }

    @Override
    public void onAccuracyChanged(
            Sensor sensor,
            int accuracy) {
    }

    @Override
    public void onDestroy() {

        if (sm != null) {
            sm.unregisterListener(this);
        }

        stopAlarmSound();
        removeOverlay();
        stopForeground(true);

        super.onDestroy();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}


