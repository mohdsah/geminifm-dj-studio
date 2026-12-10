package com.black.radiodj.audio;

import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.Build;

/**
 * Mengesan sama ada output audio sedang menggunakan fon telinga/peranti luar (berwayar, Bluetooth, USB).
 * Monitor pembesar suara dan mikrofon pada telefon yang sama menyebabkan gema dan maklum balas; dengan fon telinga
 * monitor selamat dibiarkan hidup.
 */
public final class HeadsetDetector {

    private HeadsetDetector() {
    }

    public static boolean isHeadsetConnected(AudioManager am) {
        if (am == null) {
            return false;
        }
        AudioDeviceInfo[] devices = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS);
        if (devices == null) {
            return false;
        }
        for (AudioDeviceInfo d : devices) {
            if (isHeadsetType(d.getType())) {
                return true;
            }
        }
        return false;
    }

    private static boolean isHeadsetType(int type) {
        switch (type) {
            case AudioDeviceInfo.TYPE_WIRED_HEADSET:
            case AudioDeviceInfo.TYPE_WIRED_HEADPHONES:
            case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP:
            case AudioDeviceInfo.TYPE_BLUETOOTH_SCO:
            case AudioDeviceInfo.TYPE_USB_HEADSET:
            case AudioDeviceInfo.TYPE_USB_DEVICE:
            case AudioDeviceInfo.TYPE_HEARING_AID:
                return true;
            default:
                // TYPE_BLE_HEADSET (26) hanya wujud pada API 31 ke atas.
                return Build.VERSION.SDK_INT >= 31 && type == 26;
        }
    }
}
