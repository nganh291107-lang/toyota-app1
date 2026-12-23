package com.car.kitkatlauncher;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothProfile;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.wifi.WifiConfiguration;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;

import java.lang.reflect.Method;

/**
 * Manages direct Wi-Fi AP / LocalOnlyHotspot (API 26+) and Bluetooth PAN tethering (API 16+)
 * so phones (iPhone & Android) can connect directly to the car head unit with zero router or internet.
 */
public final class CarHotspotHelper {

    public interface HotspotCallback {
        void onHotspotState(boolean active, String ssid, String password, String message);
    }

    private static final String PREFS_NAME = "car_hotspot_prefs";
    private static final String KEY_MANUAL_SSID = "manual_ap_ssid";
    private static final String KEY_MANUAL_PASS = "manual_ap_pass";
    private static final int BLUETOOTH_PROFILE_PAN = 5;

    private final Context appContext;
    private Object localOnlyReservation;
    private boolean hotspotActive = false;
    private String activeSsid = "";
    private String activePass = "";

    public CarHotspotHelper(Context context) {
        this.appContext = context.getApplicationContext();
    }

    public boolean isHotspotActive() {
        return hotspotActive;
    }

    public String getActiveSsid() {
        if (hotspotActive && !activeSsid.isEmpty()) return activeSsid;
        return getSavedManualSsid();
    }

    public String getActivePassword() {
        if (hotspotActive && !activePass.isEmpty()) return activePass;
        return getSavedManualPass();
    }

    public String getSavedManualSsid() {
        return appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_MANUAL_SSID, "CarPlay_Xe");
    }

    public String getSavedManualPass() {
        return appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_MANUAL_PASS, "12345678");
    }

    public void saveManualHotspotConfig(String ssid, String pass) {
        String s = ssid != null ? ssid.trim() : "";
        String p = pass != null ? pass.trim() : "";
        if (s.isEmpty()) s = "CarPlay_Xe";
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_MANUAL_SSID, s)
                .putString(KEY_MANUAL_PASS, p)
                .apply();
    }

    public static String buildWifiQrPayload(String ssid, String password) {
        if (ssid == null || ssid.trim().isEmpty()) return "";
        String s = escapeWifiField(ssid.trim());
        String p = password != null ? password.trim() : "";
        if (p.isEmpty()) {
            return "WIFI:T:nopass;S:" + s + ";;";
        }
        return "WIFI:T:WPA;S:" + s + ";P:" + escapeWifiField(p) + ";;";
    }

    private static String escapeWifiField(String val) {
        return val.replace("\\", "\\\\")
                .replace(";", "\\;")
                .replace(",", "\\,")
                .replace(":", "\\:");
    }

    @SuppressWarnings("deprecation")
    public void startHotspot(final HotspotCallback cb) {
        final WifiManager wm = (WifiManager) appContext.getSystemService(Context.WIFI_SERVICE);
        if (wm == null) {
            if (cb != null) cb.onHotspotState(false, "", "", "Thiết bị không hỗ trợ Wi-Fi");
            return;
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            stopHotspot();
            try {
                wm.startLocalOnlyHotspot(new WifiManager.LocalOnlyHotspotCallback() {
                    @Override
                    public void onStarted(WifiManager.LocalOnlyHotspotReservation reservation) {
                        localOnlyReservation = reservation;
                        WifiConfiguration cfg = null;
                        try {
                            cfg = reservation.getWifiConfiguration();
                        } catch (Throwable ignored) {
                        }
                        if (cfg == null && Build.VERSION.SDK_INT >= 30) {
                            try {
                                Object softApCfg = reservation.getClass().getMethod("getSoftApConfiguration").invoke(reservation);
                                if (softApCfg != null) {
                                    Object s = softApCfg.getClass().getMethod("getSsid").invoke(softApCfg);
                                    Object p = softApCfg.getClass().getMethod("getPassphrase").invoke(softApCfg);
                                    activeSsid = s != null ? s.toString() : "CarPlay_Xe";
                                    activePass = p != null ? p.toString() : "";
                                }
                            } catch (Throwable ignored) {
                            }
                        } else if (cfg != null) {
                            activeSsid = cfg.SSID != null ? cfg.SSID : "CarPlay_Xe";
                            activePass = cfg.preSharedKey != null ? cfg.preSharedKey : "";
                        }
                        hotspotActive = true;
                        if (cb != null) {
                            cb.onHotspotState(true, activeSsid, activePass,
                                    "Đầu xe đang phát Wi-Fi cục bộ");
                        }
                    }

                    @Override
                    public void onStopped() {
                        hotspotActive = false;
                        localOnlyReservation = null;
                        if (cb != null) {
                            cb.onHotspotState(false, "", "", "Điểm phát Wi-Fi xe đã tắt");
                        }
                    }

                    @Override
                    public void onFailed(int reason) {
                        tryLegacyWifiAp(wm, cb);
                    }
                }, new Handler(Looper.getMainLooper()));
                return;
            } catch (SecurityException se) {
                tryLegacyWifiAp(wm, cb);
                return;
            } catch (Throwable ignored) {
                tryLegacyWifiAp(wm, cb);
                return;
            }
        }
        tryLegacyWifiAp(wm, cb);
    }

    @SuppressWarnings("deprecation")
    private void tryLegacyWifiAp(WifiManager wm, HotspotCallback cb) {
        try {
            if (wm.isWifiEnabled()) {
                wm.setWifiEnabled(false);
            }
            WifiConfiguration apCfg = null;
            try {
                Method getCfg = wm.getClass().getMethod("getWifiApConfiguration");
                apCfg = (WifiConfiguration) getCfg.invoke(wm);
            } catch (Throwable ignored) {
            }
            if (apCfg == null) {
                apCfg = new WifiConfiguration();
                apCfg.SSID = getSavedManualSsid();
                String p = getSavedManualPass();
                if (!p.isEmpty() && p.length() >= 8) {
                    apCfg.preSharedKey = p;
                    apCfg.allowedKeyManagement.set(WifiConfiguration.KeyMgmt.WPA_PSK);
                } else {
                    apCfg.allowedKeyManagement.set(WifiConfiguration.KeyMgmt.NONE);
                }
            }
            Method setAp = wm.getClass().getMethod("setWifiApEnabled", WifiConfiguration.class, boolean.class);
            Object res = setAp.invoke(wm, apCfg, true);
            if (Boolean.TRUE.equals(res)) {
                hotspotActive = true;
                activeSsid = apCfg.SSID != null ? apCfg.SSID : getSavedManualSsid();
                activePass = apCfg.preSharedKey != null ? apCfg.preSharedKey : "";
                if (cb != null) {
                    cb.onHotspotState(true, activeSsid, activePass, "Đầu xe đang phát Wi-Fi Hotspot");
                }
                return;
            }
        } catch (Throwable ignored) {
        }
        if (cb != null) {
            cb.onHotspotState(false, getSavedManualSsid(), getSavedManualPass(),
                    "Hãy bật Điểm phát Wi-Fi hệ thống xe rồi bấm Làm mới mã");
        }
    }

    public void stopHotspot() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && localOnlyReservation != null) {
            try {
                ((WifiManager.LocalOnlyHotspotReservation) localOnlyReservation).close();
            } catch (Throwable ignored) {
            }
            localOnlyReservation = null;
        }
        hotspotActive = false;
    }

    public static void openSystemTetherSettings(Context ctx) {
        try {
            Intent i = new Intent();
            i.setClassName("com.android.settings", "com.android.settings.TetherSettings");
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
            return;
        } catch (Throwable ignored) {
        }
        try {
            Intent i = new Intent(Settings.ACTION_WIRELESS_SETTINGS);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
        } catch (Throwable ignored) {
        }
    }

    /**
     * Initiates Bluetooth PAN (Tethering) connection on an already-bonded phone so iPhone/Android
     * can reach RemoteServer over bt-pan IP without Wi-Fi.
     */
    public static void connectBluetoothPan(Context context, final BluetoothDevice device) {
        if (context == null || device == null) return;
        try {
            final BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
            if (adapter == null || !adapter.isEnabled()) return;
            adapter.getProfileProxy(context.getApplicationContext(), new BluetoothProfile.ServiceListener() {
                @Override
                public void onServiceConnected(int profile, BluetoothProfile proxy) {
                    try {
                        Method setTethering = proxy.getClass().getMethod("setBluetoothTethering", boolean.class);
                        setTethering.setAccessible(true);
                        setTethering.invoke(proxy, true);
                    } catch (Throwable ignored) {
                    }
                    try {
                        Method connect = proxy.getClass().getMethod("connect", BluetoothDevice.class);
                        connect.setAccessible(true);
                        connect.invoke(proxy, device);
                    } catch (Throwable ignored) {
                    }
                    try {
                        adapter.closeProfileProxy(profile, proxy);
                    } catch (Throwable ignored) {
                    }
                }

                @Override
                public void onServiceDisconnected(int profile) {
                }
            }, BLUETOOTH_PROFILE_PAN);
        } catch (Throwable ignored) {
        }
    }
}
