package com.win10.launcher;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.Settings;
import android.widget.Toast;

import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.getcapacitor.BridgeActivity;
import android.util.Log;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;

public class MainActivity extends BridgeActivity {

	private static final int REQUEST_PERMISSIONS = 12345;

	@Override
	public void onCreate(Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);
		checkAndRequestPermissions();
	}

	private void checkAndRequestPermissions() {
		String[] perms = new String[]{
				Manifest.permission.READ_EXTERNAL_STORAGE,
				Manifest.permission.WRITE_EXTERNAL_STORAGE,
				Manifest.permission.ACCESS_FINE_LOCATION,
				Manifest.permission.ACCESS_COARSE_LOCATION
		};

		boolean needsRequest = false;
		for (String p : perms) {
			if (ContextCompat.checkSelfPermission(this, p) != PackageManager.PERMISSION_GRANTED) {
				needsRequest = true;
				break;
			}
		}

		if (needsRequest) {
			ActivityCompat.requestPermissions(this, perms, REQUEST_PERMISSIONS);
		}

		// Request MANAGE_EXTERNAL_STORAGE on Android 11+
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
			if (!Environment.isExternalStorageManager()) {
				try {
					Intent intent = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
					intent.setData(Uri.parse("package:" + getPackageName()));
					startActivity(intent);
				} catch (Exception e) {
					Intent intent = new Intent();
					intent.setAction(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION);
					startActivity(intent);
				}
			}
		}

		// Request overlay/system alert window permission
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
			if (!Settings.canDrawOverlays(this)) {
				Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
						Uri.parse("package:" + getPackageName()));
				startActivity(intent);
			}
		}

		// Direct user to Usage Access Settings to grant PACKAGE_USAGE_STATS
		Intent usageIntent = new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS);
		startActivity(usageIntent);

		// Note: Some permissions such as QUERY_ALL_PACKAGES and BIND_ACCESSIBILITY_SERVICE
		// require the user to enable settings or are granted by system / privileged installers.
		Toast.makeText(this, "Permissions: please grant storage/overlay/usage-access when prompted.", Toast.LENGTH_LONG).show();
	}

	@Override
	public void onResume() {
		super.onResume();
		// Check for command file and execute commands written by web UI
		processCommandFile();
	}

	private void processCommandFile() {
		try {
			File cmdFile = new File(getFilesDir(), "commands.json");
			if (!cmdFile.exists()) return;

			byte[] data;
			try (FileInputStream fis = new FileInputStream(cmdFile)) {
				data = new byte[(int) cmdFile.length()];
				fis.read(data);
			}

			String s = new String(data, StandardCharsets.UTF_8).trim();
			if (s.length() == 0) return;

			JSONArray arr = new JSONArray(s);
			for (int i = 0; i < arr.length(); i++) {
				JSONObject o = arr.getJSONObject(i);
				String type = o.optString("type", "");
				if ("launch_app".equals(type)) {
					String pkg = o.optString("package", "");
					if (pkg.length() > 0) launchApp(pkg);
				}
			}

			// Clear commands file after processing
			try (FileOutputStream fos = new FileOutputStream(cmdFile, false)) {
				fos.write("[]".getBytes(StandardCharsets.UTF_8));
			}
		} catch (Exception e) {
			Log.w("MainActivity", "Failed to process command file", e);
		}
	}

	private void launchApp(String packageName) {
		try {
			PackageManager pm = getPackageManager();
			Intent intent = pm.getLaunchIntentForPackage(packageName);
			if (intent == null) {
				Toast.makeText(this, "Cannot find app: " + packageName, Toast.LENGTH_SHORT).show();
				return;
			}
			intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);

			// Try to hint multi-window/freeform where supported (best-effort)
			if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
				// Using standard flags; true freeform may require platform support or reflection.
				intent.addFlags(Intent.FLAG_ACTIVITY_MULTIPLE_TASK);
			}

			startActivity(intent);
		} catch (Exception e) {
			Toast.makeText(this, "Failed to launch: " + packageName, Toast.LENGTH_SHORT).show();
		}
	}
}
