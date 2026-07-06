package com.win10.launcher;

import android.content.Intent;
import android.os.Build;
import android.util.Log;
import android.app.ActivityOptions;
import android.graphics.Rect;
import android.os.Bundle;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;

import org.json.JSONArray;
import org.json.JSONObject;

import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.PluginMethod;

@CapacitorPlugin(name = "NotificationBridge")
public class NotificationBridgePlugin extends Plugin {

    private static NotificationBridgePlugin instance = null;

    @Override
    public void load() {
        instance = this;
    }

    public static void sendNotificationEvent(String pkg, String title, String text, long when) {
        if (instance == null) return;
        JSObject data = new JSObject();
        data.put("pkg", pkg);
        data.put("title", title);
        data.put("text", text);
        data.put("when", when);
        instance.notifyListeners("notificationReceived", data);
    }

    @PluginMethod
    public void launchApp(PluginCall call) {
        String packageName = call.getString("package");
        boolean freeform = call.getBoolean("freeform", false);
        if (packageName == null || packageName.isEmpty()) {
            call.reject("`package` is required");
            return;
        }

        try {
            Intent intent = getActivity().getPackageManager().getLaunchIntentForPackage(packageName);
            if (intent == null) {
                call.reject("Cannot find package: " + packageName);
                return;
            }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            intent.addFlags(Intent.FLAG_ACTIVITY_MULTIPLE_TASK);

            // Best-effort freeform hint using ActivityOptions where available
            if (freeform && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                try {
                    // Create a small default bounds for freeform window
                    Rect bounds = new Rect(0, 0, 800, 600);
                    ActivityOptions opts = ActivityOptions.makeBasic();
                    try {
                        // Try to call setLaunchBounds via reflection (present on some platforms)
                        java.lang.reflect.Method m = opts.getClass().getMethod("setLaunchBounds", Rect.class);
                        m.invoke(opts, bounds);
                    } catch (NoSuchMethodException nsme) {
                        // ignore - not available
                    }

                    Bundle b = opts.toBundle();
                    getActivity().startActivity(intent, b);
                    JSObject res = new JSObject();
                    res.put("launched", true);
                    call.resolve(res);
                    return;
                } catch (Throwable t) {
                    // Fallback to normal start
                    Log.w("NotificationBridge", "Freeform attempt failed, falling back", t);
                }
            }

            getActivity().startActivity(intent);

            JSObject res = new JSObject();
            res.put("launched", true);
            call.resolve(res);
        } catch (Exception e) {
            Log.w("NotificationBridge", "Failed to launch app", e);
            call.reject("Failed to launch: " + e.getMessage());
        }
    }

    @PluginMethod
    public void getNotifications(PluginCall call) {
        try {
            File file = new File(getContext().getFilesDir(), "notifications.json");
            String data = "[]";
            if (file.exists()) {
                try (FileInputStream fis = new FileInputStream(file)) {
                    byte[] buf = new byte[(int) file.length()];
                    fis.read(buf);
                    data = new String(buf, "UTF-8");
                }
            }
            JSObject res = new JSObject();
            res.put("notifications", data);
            call.resolve(res);
        } catch (IOException e) {
            call.reject("failed_to_read", e.getMessage());
        }
    }

    @PluginMethod
    public void clearNotifications(PluginCall call) {
        try {
            File file = new File(getContext().getFilesDir(), "notifications.json");
            try (FileOutputStream fos = new FileOutputStream(file, false)) {
                fos.write("[]".getBytes("UTF-8"));
            }
            JSObject res = new JSObject();
            res.put("cleared", true);
            call.resolve(res);
        } catch (IOException e) {
            call.reject("failed_to_clear", e.getMessage());
        }
    }

    @PluginMethod
    public void removeNotification(PluginCall call) {
        Long whenObj = call.getLong("when", -1L);
        long when = whenObj == null ? -1L : whenObj.longValue();
        if (when < 0) {
            call.reject("`when` timestamp required");
            return;
        }
        try {
            File file = new File(getContext().getFilesDir(), "notifications.json");
            if (!file.exists()) {
                call.resolve(new JSObject());
                return;
            }
            String data;
            try (FileInputStream fis = new FileInputStream(file)) {
                byte[] buf = new byte[(int) file.length()];
                fis.read(buf);
                data = new String(buf, "UTF-8");
            }
            JSONArray arr = new JSONArray(data);
            JSONArray out = new JSONArray();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                long w = o.optLong("when", -1);
                if (w == when) continue;
                out.put(o);
            }
            try (FileOutputStream fos = new FileOutputStream(file, false)) {
                fos.write(out.toString().getBytes("UTF-8"));
            }
            JSObject res = new JSObject();
            res.put("removed", true);
            call.resolve(res);
        } catch (Exception e) {
            call.reject("failed_to_remove", e.getMessage());
        }
    }
}
