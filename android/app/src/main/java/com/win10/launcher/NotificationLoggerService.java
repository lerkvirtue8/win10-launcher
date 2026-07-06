package com.win10.launcher;

import android.content.Context;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;

public class NotificationLoggerService extends NotificationListenerService {

    private static final String TAG = "NotificationLogger";
    private static final String FILE_NAME = "notifications.json";

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        try {
            JSONObject n = new JSONObject();
            String pkg = sbn.getPackageName();
            n.put("pkg", pkg);
            String titleStr = null;
            String textStr = null;
            if (sbn.getNotification().extras != null) {
                CharSequence title = sbn.getNotification().extras.getCharSequence("android.title");
                CharSequence text = sbn.getNotification().extras.getCharSequence("android.text");
                titleStr = title == null ? null : title.toString();
                textStr = text == null ? null : text.toString();
                n.put("title", titleStr == null ? JSONObject.NULL : titleStr);
                n.put("text", textStr == null ? JSONObject.NULL : textStr);
            }
            long when = sbn.getPostTime();
            n.put("when", when);

            appendNotification(n);

            // Emit event to JS via plugin if available
            try {
                NotificationBridgePlugin.sendNotificationEvent(pkg, titleStr, textStr, when);
            } catch (Throwable t) {
                Log.w(TAG, "NotificationBridge send failed", t);
            }
        } catch (JSONException e) {
            Log.e(TAG, "Failed to serialize notification", e);
        }
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        try {
            // Mark removal by writing a simple removal record (optional enhancement)
            JSONObject n = new JSONObject();
            n.put("pkg", sbn.getPackageName());
            n.put("removed", true);
            n.put("when", System.currentTimeMillis());
            appendNotification(n);
        } catch (JSONException e) {
            Log.w(TAG, "Failed to log removal", e);
        }
    }

    private void appendNotification(JSONObject n) {
        try {
            File file = new File(getFilesDir(), FILE_NAME);
            JSONArray arr = new JSONArray();
            if (file.exists()) {
                try (FileInputStream fis = new FileInputStream(file)) {
                    byte[] data = new byte[(int) file.length()];
                    fis.read(data);
                    String s = new String(data, "UTF-8");
                    if (s.trim().length() > 0) arr = new JSONArray(s);
                } catch (Exception e) {
                    Log.w(TAG, "Could not read existing notifications", e);
                }
            }

            // De-duplicate: avoid adding exact duplicates (same pkg/title/text within short window)
            boolean duplicate = false;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject ex = arr.optJSONObject(i);
                if (ex == null) {
                    continue;
                }
                String epkg = ex.optString("pkg", "");
                String et = ex.optString("text", "");
                String etitle = ex.optString("title", "");
                long ewhen = ex.optLong("when", 0);
                long when = n.optLong("when", 0);
                if (epkg.equals(n.optString("pkg", "")) &&
                        etitle.equals(n.optString("title", "")) &&
                        et.equals(n.optString("text", "")) &&
                        Math.abs(ewhen - when) < 5000) {
                    duplicate = true;
                    break;
                }
            }

            if (!duplicate) {
                arr.put(n);

                try (FileOutputStream fos = new FileOutputStream(file, false)) {
                    fos.write(arr.toString().getBytes("UTF-8"));
                }
            }
        } catch (IOException e) {
            Log.e(TAG, "Failed to append notification", e);
        }
    }
}
