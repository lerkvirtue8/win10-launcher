package com.win10.launcher;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityEvent;
import android.widget.Toast;

public class AccessibilityServiceImpl extends AccessibilityService {

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // Minimal implementation: could be extended to support launcher-specific features.
        // Keep lightweight to avoid performance issues.
        if (event != null && event.getEventType() != AccessibilityEvent.TYPE_VIEW_HOVER_ENTER) {
            // Do not spam toasts in production; this is only a placeholder.
            Toast.makeText(this, "Accessibility event received", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onInterrupt() {
        // Required override.
    }
}
