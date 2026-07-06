document.addEventListener('DOMContentLoaded', async () => {
  console.log('Capacitor setup script running');
  const Caps = window.Capacitor || window.CapacitorPlugins || null;
  if (!window.Capacitor || !window.Capacitor.Plugins) {
    console.log('Capacitor not available in Web context.');
    return;
  }

  const { Device, App, Filesystem } = window.Capacitor.Plugins;

  try {
    if (Device && Device.getInfo) {
      const info = await Device.getInfo();
      console.log('Device info:', info);
    }
  } catch (e) {
    console.warn('Device plugin not available or failed:', e);
  }

  try {
    if (App && App.addListener) {
      App.addListener('appStateChange', (state) => {
        console.log('App state changed', state);
      });
    }
  } catch (e) {
    console.warn('App plugin not available or failed:', e);
  }

  try {
    if (Filesystem && Filesystem.readdir) {
      // Try listing app data dir as a quick smoke test
      const dir = await Filesystem.readdir({ path: '/', directory: window.Capacitor.Plugins.Filesystem && window.Capacitor.Plugins.Filesystem.Directory ? window.Capacitor.Plugins.Filesystem.Directory.External : 0 });
      console.log('Filesystem root listing:', dir);
    }
  } catch (e) {
    console.warn('Filesystem access failed (may need runtime/storage permission):', e);
  }

  // NOTE: For special permissions like MANAGE_EXTERNAL_STORAGE, OVERLAY, and USAGE_ACCESS
  // the Android native activity will open the appropriate Settings screen on startup.
});

// Poll notifications file written by native NotificationLoggerService
async function pollNotifications() {
  if (!window.Capacitor || !window.Capacitor.Plugins || !window.Capacitor.Plugins.Filesystem) return;
  const Filesystem = window.Capacitor.Plugins.Filesystem;
  try {
    const path = { path: 'notifications.json', directory: Filesystem.Directory.Files };
    const stat = await Filesystem.stat(path).catch(() => null);
    if (!stat) return;
    const read = await Filesystem.readFile(path).catch(() => null);
    if (!read || !read.data) return;
    const text = decodeURIComponent(escape(atob(read.data)));
    let arr = [];
    try { arr = JSON.parse(text); } catch (e) { console.warn('Failed parsing notifications:', e); }

    const container = document.getElementById('acNotifications');
    if (!container) return;
    container.innerHTML = '';
    arr.reverse();
    arr.forEach(n => {
      const el = document.createElement('div');
      el.className = 'ac-notification';
      const h = document.createElement('h4');
      h.textContent = n.title || n.pkg;
      const p = document.createElement('p');
      p.textContent = n.text || '';
      const t = document.createElement('div');
      t.className = 'ac-time';
      t.textContent = new Date(n.when || Date.now()).toLocaleString();
      el.appendChild(h); el.appendChild(p); el.appendChild(t);
      container.appendChild(el);
    });
  } catch (e) {
    // Non-fatal
  }
}

setInterval(pollNotifications, 2000);

// Also listen to real-time events from native NotificationBridge plugin if available
function renderNotificationToActionCenter(n) {
  const container = document.getElementById('acNotifications');
  if (!container) return;
  const el = document.createElement('div');
  el.className = 'ac-notification';
  const h = document.createElement('h4');
  h.textContent = n.title || n.pkg;
  const p = document.createElement('p');
  p.textContent = n.text || '';
  const t = document.createElement('div');
  t.className = 'ac-time';
  t.textContent = new Date(n.when || Date.now()).toLocaleString();
  el.appendChild(h); el.appendChild(p); el.appendChild(t);
  container.insertBefore(el, container.firstChild);
}

if (window.Capacitor && window.Capacitor.Plugins && window.Capacitor.Plugins.NotificationBridge && window.Capacitor.Plugins.NotificationBridge.addListener) {
  window.Capacitor.Plugins.NotificationBridge.addListener('notificationReceived', (n) => {
    try { renderNotificationToActionCenter(n); } catch (e) {}
  });
}

// Expose a helper to launch apps via the native plugin (preferred over file-based commands)
window.launchApp = async function(packageName, opts = {}) {
  try {
    if (window.Capacitor && window.Capacitor.Plugins && window.Capacitor.Plugins.NotificationBridge && window.Capacitor.Plugins.NotificationBridge.launchApp) {
      return await window.Capacitor.Plugins.NotificationBridge.launchApp({ package: packageName, freeform: !!opts.freeform });
    }

    // Fallback: write to commands.json in app files dir so native onResume processor can pick it up
    try {
      const { Filesystem } = window.Capacitor.Plugins;
      const cmd = [{ type: 'launch_app', package: packageName }];
      await Filesystem.writeFile({ path: 'commands.json', directory: Filesystem.Directory.Files, data: JSON.stringify(cmd) });
      return { queued: true };
    } catch (e) {
      console.warn('Fallback write to commands.json failed', e);
      throw new Error('NotificationBridge plugin not available and fallback failed');
    }
  } catch (e) {
    console.warn('launchApp failed', e);
    return { error: e };
  }
}

// Notification bridge helpers
window.getNotifications = async function() {
  try {
    if (window.Capacitor && window.Capacitor.Plugins && window.Capacitor.Plugins.NotificationBridge && window.Capacitor.Plugins.NotificationBridge.getNotifications) {
      const res = await window.Capacitor.Plugins.NotificationBridge.getNotifications();
      if (res && res.notifications) {
        try { return JSON.parse(res.notifications); } catch (e) { return res.notifications; }
      }
      return [];
    }
    return [];
  } catch (e) {
    console.warn('getNotifications failed', e);
    return [];
  }
}

window.clearNotifications = async function() {
  try {
    if (window.Capacitor && window.Capacitor.Plugins && window.Capacitor.Plugins.NotificationBridge && window.Capacitor.Plugins.NotificationBridge.clearNotifications) {
      return await window.Capacitor.Plugins.NotificationBridge.clearNotifications();
    }
    return { error: 'plugin_missing' };
  } catch (e) {
    console.warn('clearNotifications failed', e);
    return { error: e };
  }
}

window.removeNotification = async function(when) {
  try {
    if (window.Capacitor && window.Capacitor.Plugins && window.Capacitor.Plugins.NotificationBridge && window.Capacitor.Plugins.NotificationBridge.removeNotification) {
      return await window.Capacitor.Plugins.NotificationBridge.removeNotification({ when });
    }
    return { error: 'plugin_missing' };
  } catch (e) {
    console.warn('removeNotification failed', e);
    return { error: e };
  }
}
