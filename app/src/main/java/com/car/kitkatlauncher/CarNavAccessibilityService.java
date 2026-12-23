package com.car.kitkatlauncher;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.provider.Settings;
import android.view.accessibility.AccessibilityEvent;

/**
 * Lightweight optional AccessibilityService providing genuine system-wide Back, Home,
 * and Recents actions for head units without physical hardware buttons (API 16+).
 */
public class CarNavAccessibilityService extends AccessibilityService {

    private static volatile CarNavAccessibilityService activeInstance;

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        activeInstance = this;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
    }

    @Override
    public void onInterrupt() {
    }

    @Override
    public boolean onUnbind(android.content.Intent intent) {
        if (activeInstance == this) {
            activeInstance = null;
        }
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        if (activeInstance == this) {
            activeInstance = null;
        }
        super.onDestroy();
    }

    public static boolean isServiceEnabled(Context ctx) {
        if (activeInstance != null) return true;
        if (ctx == null) return false;
        try {
            String enabled = Settings.Secure.getString(
                    ctx.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            return enabled != null && enabled.contains(CarNavAccessibilityService.class.getName());
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean performBack() {
        CarNavAccessibilityService svc = activeInstance;
        return svc != null && svc.performGlobalAction(GLOBAL_ACTION_BACK);
    }

    public static boolean performHome() {
        CarNavAccessibilityService svc = activeInstance;
        return svc != null && svc.performGlobalAction(GLOBAL_ACTION_HOME);
    }

    public static boolean performRecents() {
        CarNavAccessibilityService svc = activeInstance;
        return svc != null && svc.performGlobalAction(GLOBAL_ACTION_RECENTS);
    }
}
