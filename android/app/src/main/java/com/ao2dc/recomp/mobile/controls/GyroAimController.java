package com.ao2dc.recomp.mobile.controls;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.view.Display;
import android.view.Surface;
import android.view.WindowManager;

import com.ao2dc.recomp.mobile.core.AppPrefs;
import com.ao2dc.recomp.mobile.game.NativeBridge;

/**
 * Low-latency gyroscope aim controller for precision third-person aiming in Army of Two: TDC.
 *
 * Compensates for landscape orientation (ROTATION_90 vs ROTATION_270), applies exponential
 * smoothing to suppress hand jitter, and streams additive right-stick deltas to NativeBridge.
 */
public final class GyroAimController implements SensorEventListener {

    public interface GyroListener {
        void onGyroDelta(int gx, int gy);
    }

    private final SensorManager sensorManager;
    private final Sensor gyroSensor;
    private final WindowManager windowManager;
    private GyroListener listener;

    private String mode = AppPrefs.GYRO_ADS_ONLY;
    private float sensitivity = 1.0f;
    private boolean invertY = false;
    private volatile boolean adsActive = false;
    private boolean registered = false;

    private float smoothYaw = 0f;
    private float smoothPitch = 0f;

    public GyroAimController(Context context) {
        this.sensorManager = (SensorManager) context.getSystemService(Context.SENSOR_SERVICE);
        this.gyroSensor = sensorManager != null
                ? sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE) : null;
        this.windowManager = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
    }

    public boolean isHardwareAvailable() {
        return gyroSensor != null;
    }

    public void setListener(GyroListener listener) {
        this.listener = listener;
    }

    public void configure(String mode, float sensitivity, boolean invertY) {
        this.mode = mode != null ? mode : AppPrefs.GYRO_OFF;
        this.sensitivity = sensitivity;
        this.invertY = invertY;
        if (AppPrefs.GYRO_OFF.equals(this.mode)) {
            emitZero();
        }
    }

    public void setAdsActive(boolean active) {
        this.adsActive = active;
        if (!active && AppPrefs.GYRO_ADS_ONLY.equals(mode)) {
            smoothYaw = 0f;
            smoothPitch = 0f;
            emitZero();
        }
    }

    public void start() {
        if (registered || sensorManager == null || gyroSensor == null) return;
        sensorManager.registerListener(this, gyroSensor, SensorManager.SENSOR_DELAY_GAME);
        registered = true;
    }

    public void stop() {
        if (!registered || sensorManager == null) return;
        sensorManager.unregisterListener(this);
        registered = false;
        emitZero();
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (event.sensor.getType() != Sensor.TYPE_GYROSCOPE) return;
        boolean enabled = AppPrefs.GYRO_ALWAYS.equals(mode)
                || (AppPrefs.GYRO_ADS_ONLY.equals(mode) && adsActive);
        if (!enabled) {
            return;
        }

        // Map device gyro axes to landscape viewport yaw (turn left/right) and pitch (aim up/down)
        int rotation = Surface.ROTATION_90;
        if (windowManager != null) {
            @SuppressWarnings("deprecation")
            Display d = windowManager.getDefaultDisplay();
            if (d != null) rotation = d.getRotation();
        }

        float rawX = event.values[0];
        float rawY = event.values[1];
        float rawZ = event.values[2];

        float yaw;
        float pitch;
        if (rotation == Surface.ROTATION_270) {
            yaw = -rawX - rawZ * 0.35f;
            pitch = -rawY;
        } else {
            yaw = rawX + rawZ * 0.35f;
            pitch = rawY;
        }

        // Low-pass filter (alpha=0.45) balances fast flick tracking and zero jitter
        smoothYaw = smoothYaw * 0.55f + yaw * 0.45f;
        smoothPitch = smoothPitch * 0.55f + pitch * 0.45f;

        int[] axes = TouchControlModel.computeGyroAxes(smoothYaw, smoothPitch, sensitivity, invertY);
        NativeBridge.setGyroDelta(axes[0], axes[1]);
        if (listener != null) {
            listener.onGyroDelta(axes[0], axes[1]);
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {}

    private void emitZero() {
        NativeBridge.setGyroDelta(0, 0);
        if (listener != null) {
            listener.onGyroDelta(0, 0);
        }
    }
}
