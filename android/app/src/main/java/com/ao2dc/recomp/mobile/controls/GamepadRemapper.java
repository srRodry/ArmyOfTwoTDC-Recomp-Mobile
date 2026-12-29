package com.ao2dc.recomp.mobile.controls;

import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;

/**
 * Detects physical Bluetooth / USB-C gamepads (Xbox, DualSense, Backbone, GameSir, Odin) so
 * the tactical touch HUD can auto-hide cleanly when a real controller is used and re-appear
 * on the first screen touch.
 */
public final class GamepadRemapper {

    public interface ControllerActivityListener {
        void onPhysicalGamepadUsed(String deviceName);
    }

    private ControllerActivityListener listener;

    public void setListener(ControllerActivityListener listener) {
        this.listener = listener;
    }

    public boolean inspectKeyEvent(KeyEvent event) {
        if (event == null) return false;
        int src = event.getSource();
        boolean isGamepad = (src & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
                || (src & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
                || (src & InputDevice.SOURCE_DPAD) == InputDevice.SOURCE_DPAD;
        if (isGamepad && listener != null) {
            InputDevice dev = event.getDevice();
            listener.onPhysicalGamepadUsed(dev != null ? dev.getName() : "Gamepad");
        }
        return false; // Let SDL3 / ReXGlue HID consume the physical controller directly
    }

    public boolean inspectMotionEvent(MotionEvent event) {
        if (event == null) return false;
        if ((event.getSource() & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK) {
            float lx = Math.abs(event.getAxisValue(MotionEvent.AXIS_X));
            float ly = Math.abs(event.getAxisValue(MotionEvent.AXIS_Y));
            float rx = Math.abs(event.getAxisValue(MotionEvent.AXIS_Z));
            float ry = Math.abs(event.getAxisValue(MotionEvent.AXIS_RZ));
            if (lx > 0.2f || ly > 0.2f || rx > 0.2f || ry > 0.2f) {
                if (listener != null) {
                    InputDevice dev = event.getDevice();
                    listener.onPhysicalGamepadUsed(dev != null ? dev.getName() : "Gamepad");
                }
            }
        }
        return false;
    }
}
